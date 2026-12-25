package com.snail.platform.framework.cache.local;

import com.snail.platform.framework.cache.internal.CacheBackend;
import com.snail.platform.framework.cache.internal.CacheBackendFactory;
import com.snail.platform.framework.cache.internal.CacheHealth;
import com.snail.platform.framework.core.clock.SnailClock;
import java.util.Objects;

/**
 * 本地缓存提供者工厂；每次创建都产生独立 Caffeine 实例。
 */
public final class LocalCacheBackendFactory implements CacheBackendFactory {

    /** 本地实例默认最大条目数。 */
    private final int maximumSize;
    /** 是否开启 Caffeine 统计。 */
    private final boolean statistics;
    /** 统一时钟，决定 TTL 与过期判断。 */
    private final SnailClock clock;

    /**
     * @param maximumSize 默认容量
     * @param statistics 是否记录统计
     * @param clock 统一时钟
     */
    public LocalCacheBackendFactory(int maximumSize, boolean statistics, SnailClock clock) {
        this.maximumSize = maximumSize;
        this.statistics = statistics;
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** {@inheritDoc} */
    @Override
    public String provider() {
        return "local";
    }

    /** {@inheritDoc} */
    @Override
    public CacheBackend create(String cachePrefix) {
        return new LocalCacheBackend(maximumSize, statistics, clock);
    }

    /** {@inheritDoc} */
    @Override
    public CacheHealth health() {
        return new CacheHealth(true, provider());
    }
}
