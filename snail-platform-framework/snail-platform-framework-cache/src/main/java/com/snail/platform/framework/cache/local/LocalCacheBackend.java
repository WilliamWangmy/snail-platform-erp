package com.snail.platform.framework.cache.local;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import com.github.benmanes.caffeine.cache.RemovalCause;
import com.github.benmanes.caffeine.cache.stats.CacheStats;
import com.snail.platform.framework.cache.internal.CacheBackend;
import com.snail.platform.framework.cache.internal.CacheEntry;
import com.snail.platform.framework.cache.internal.CacheHealth;
import com.snail.platform.framework.core.clock.SnailClock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

/**
 * 单逻辑缓存独占的 Caffeine 后端；不同缓存之间不共享条目或容量计数。
 *
 * <p>TTL 与 SnailClock 对齐；单调 ticker 在墙钟回拨时保持不倒退。
 * 过期由 Caffeine 在读写时惰性清理，不启动后台线程。容量淘汰单独计数，
 * 显式失效与过期不会混入容量淘汰指标。</p>
 */
public final class LocalCacheBackend implements CacheBackend {

    /** 本地缓存实例，只由本对象持有。 */
    private final Cache<String, Stored> cache;
    /** 因容量被淘汰的累计数量。 */
    private final AtomicLong sizeEvictions = new AtomicLong();

    /**
     * @param maximumSize 本实例最大条目数（含空值哨兵）
     * @param statistics 是否开启 Caffeine 命中/加载/淘汰统计
     * @param clock 统一时钟
     */
    public LocalCacheBackend(int maximumSize, boolean statistics, SnailClock clock) {
        if (maximumSize <= 0) {
            throw new IllegalArgumentException("maximumSize must be positive");
        }
        AtomicLong lastTick = new AtomicLong(Long.MIN_VALUE);
        LongSupplier ticker = () -> {
            Instant now = clock.now();
            long candidate = now.getEpochSecond() * 1_000_000_000L + now.getNano();
            return lastTick.updateAndGet(previous -> Math.max(previous, candidate));
        };
        Caffeine<String, Stored> builder = Caffeine.newBuilder()
                .maximumSize(maximumSize)
                .ticker(ticker::getAsLong)
                .expireAfter(new Expiry<String, Stored>() {
                    /** 新写入从零开始计时。 */
                    @Override
                    public long expireAfterCreate(String key, Stored value, long currentTime) {
                        return value.ttlNanos();
                    }

                    /** 覆盖旧值时重新使用本次写入的 TTL，不继承旧值剩余寿命。 */
                    @Override
                    public long expireAfterUpdate(String key, Stored value, long currentTime, long currentDuration) {
                        return value.ttlNanos();
                    }

                    /** 读取不续期，避免热点 key 永不过期。 */
                    @Override
                    public long expireAfterRead(String key, Stored value, long currentTime, long currentDuration) {
                        return currentDuration;
                    }
                })
                .removalListener((String key, Stored value, RemovalCause cause) -> {
                    if (cause == RemovalCause.SIZE) {
                        sizeEvictions.incrementAndGet();
                    }
                });
        if (statistics) {
            builder.recordStats();
        }
        this.cache = builder.build();
    }

    /** {@inheritDoc} */
    @Override
    public CacheEntry get(String physicalKey) {
        Stored stored = cache.getIfPresent(physicalKey);
        return stored == null ? null : stored.entry();
    }

    /** {@inheritDoc} */
    @Override
    public void put(String physicalKey, CacheEntry entry, Duration ttl) {
        long nanos = positiveNanos(ttl);
        cache.put(physicalKey, new Stored(entry, nanos));
    }

    /** {@inheritDoc} */
    @Override
    public boolean evict(String physicalKey) {
        Stored previous = cache.asMap().remove(physicalKey);
        return previous != null;
    }

    /** {@inheritDoc} */
    @Override
    public CacheHealth health() {
        return new CacheHealth(true, "local");
    }

    /** {@inheritDoc} */
    @Override
    public long estimatedSize() {
        return cache.estimatedSize();
    }

    /** {@inheritDoc} */
    @Override
    public long sizeEvictionCount() {
        return sizeEvictions.get();
    }

    /**
     * 返回 Caffeine 统计快照；只有构造时开启 statistics 才包含实际记录。
     *
     * @return 本实例只读统计
     */
    public CacheStats stats() {
        return cache.stats();
    }

    /**
     * 主动执行容量淘汰与过期清理，供容量验证和有界维护使用；不改变 TTL 或容量策略。
     */
    public void cleanUp() {
        cache.cleanUp();
    }

    /** 清理本实例条目并停止其引用，绝不触碰其它逻辑缓存。 */
    @Override
    public void close() {
        cache.invalidateAll();
        cache.cleanUp();
    }

    /** 将正 Duration 转为纳秒；Ttl 上限由管理器保证，这里仍防御零值。 */
    private static long positiveNanos(Duration ttl) {
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("ttl must be positive");
        }
        return ttl.toNanos();
    }

    /**
     * Caffeine 内部值，仅额外保存本次写入的 TTL。
     *
     * @param entry 不可变条目
     * @param ttlNanos 写入时存活纳秒
     */
    private record Stored(CacheEntry entry, long ttlNanos) {
    }
}
