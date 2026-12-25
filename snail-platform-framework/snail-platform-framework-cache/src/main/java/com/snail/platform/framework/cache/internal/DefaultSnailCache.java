package com.snail.platform.framework.cache.internal;

import com.snail.platform.framework.cache.CacheClosedException;
import com.snail.platform.framework.cache.CacheCodecException;
import com.snail.platform.framework.cache.CacheException;
import com.snail.platform.framework.cache.CacheFailurePolicy;
import com.snail.platform.framework.cache.CacheKey;
import com.snail.platform.framework.cache.CacheLookup;
import com.snail.platform.framework.cache.CacheScope;
import com.snail.platform.framework.cache.CacheSpec;
import com.snail.platform.framework.cache.CacheTimeoutException;
import com.snail.platform.framework.cache.CacheTypeMismatchException;
import com.snail.platform.framework.cache.CacheUnavailableException;
import com.snail.platform.framework.cache.CacheValueCodec;
import com.snail.platform.framework.cache.SnailCache;
import com.snail.platform.framework.cache.codec.WhitelistValueCodec;
import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 默认逻辑缓存：负责物理 key 隔离、空值语义、故障策略、受控编解码与 single-flight。
 *
 * <p>底层 SPI 只返回字节条目，命中值每次解码为独立对象；缓存键中不含可打印业务值，
 * 日志与标签也不包含物理 key。</p>
 */
public final class DefaultSnailCache implements SnailCache, CacheGaugeSource {

    /** 日志只输出模块、缓存名、操作与异常类别。 */
    private static final Logger LOG = LoggerFactory.getLogger(DefaultSnailCache.class);
    /** 空值哨兵的生存时间上限，防止空结果长期阻止数据更新。 */
    private static final Duration NULL_TTL_CAP = Duration.ofSeconds(30);
    /** 空值哨兵最多取正常 TTL 的十分之一。 */
    private static final int NULL_TTL_DIVISOR = 10;
    /** 内置白名单编解码器无状态，可安全共享。 */
    private static final CacheValueCodec DEFAULT_CODEC = new WhitelistValueCodec();

    /** 已解析的模块名。 */
    private final String module;
    /** 缓存所属范围，用于每次解析动态租户。 */
    private final CacheScope scope;
    /** 不可变规格。 */
    private final CacheSpec spec;
    /** 有效 TTL。 */
    private final Duration ttl;
    /** 单 key 回源等待上限，不限制主 loader 的总执行时间。 */
    private final long loadTimeoutNanos;
    /** 编码器只来自本实例规格。 */
    private final CacheValueCodec codec;
    /** 本实例独享的后端。 */
    private final CacheBackend backend;
    /** 低基数观测分发器。 */
    private final CacheMetrics metrics;
    /** 全局前缀及逻辑缓存身份前缀。 */
    private final String keyPrefix;
    /** 写入抖动随机源；测试可注入固定种子。 */
    private final RandomGenerator random;
    /** 进程内 single-flight 表，键为完整物理 key。 */
    private final ConcurrentHashMap<String, CompletableFuture<Object>> flights = new ConcurrentHashMap<>();
    /** 关闭后禁止所有入口继续访问。 */
    private final AtomicBoolean closed = new AtomicBoolean();

    /**
     * 由管理器在锁内创建并完成默认值解析。
     *
     * @param scope 缓存范围
     * @param spec 不可变规格
     * @param effectiveTtl 解析后的正 TTL
     * @param keyPrefix 本缓存隔离前缀
     * @param backend 独占后端
     * @param metrics 观测分发器
     * @param random 抖动随机源
     */
    public DefaultSnailCache(CacheScope scope, CacheSpec spec, Duration effectiveTtl, String keyPrefix,
                             CacheBackend backend, CacheMetrics metrics, RandomGenerator random) {
        this.scope = Objects.requireNonNull(scope, "scope");
        this.module = scope.module();
        this.spec = Objects.requireNonNull(spec, "spec");
        this.ttl = Objects.requireNonNull(effectiveTtl, "effectiveTtl");
        if (ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("effectiveTtl must be positive");
        }
        this.loadTimeoutNanos = spec.loadTimeout().toNanos();
        this.codec = spec.valueCodec().orElse(DEFAULT_CODEC);
        this.backend = Objects.requireNonNull(backend, "backend");
        this.metrics = Objects.requireNonNull(metrics, "metrics");
        this.keyPrefix = Objects.requireNonNull(keyPrefix, "keyPrefix");
        this.random = Objects.requireNonNull(random, "random");
    }

    /** {@inheritDoc} */
    @Override
    public String name() {
        return spec.name();
    }

    /** {@inheritDoc} */
    @Override
    public String version() {
        return spec.version();
    }

    /** @return 创建时冻结的完整规格，供管理器检测身份配置冲突 */
    public CacheSpec spec() {
        return spec;
    }

    /** {@inheritDoc} */
    @Override
    public <T> CacheLookup<T> get(CacheKey key, Class<T> type) {
        checkOpen();
        Objects.requireNonNull(type, "type");
        return readAt(physicalKey(key), type);
    }

    /** 按已解析的物理 key 读取，供普通读取与回源在固定租户上共享同一套编解码逻辑。 */
    private <T> CacheLookup<T> readAt(String physicalKey, Class<T> type) {
        CacheEntry entry;
        try {
            entry = backend.get(physicalKey);
        } catch (RuntimeException ex) {
            backendFailure("get", ex);
            return CacheLookup.miss();
        }
        if (entry == null) {
            metrics.miss(this);
            return CacheLookup.miss();
        }
        if (entry.nullValue()) {
            metrics.hit(this);
            return CacheLookup.nullValue();
        }
        Object value;
        try {
            value = decode(entry.payload());
        } catch (CacheCodecException ex) {
            // 坏载荷是可回源的读失败：普通性能缓存降级为 miss，严格缓存必须显式失败。
            metrics.failure(this, "get");
            if (spec.failurePolicy() == CacheFailurePolicy.STRICT) {
                throw ex;
            }
            return CacheLookup.miss();
        }
        if (!type.isInstance(value)) {
            throw new CacheTypeMismatchException(type);
        }
        metrics.hit(this);
        return CacheLookup.hit(type.cast(value));
    }

    /** {@inheritDoc} */
    @Override
    public <T> void put(CacheKey key, T value) {
        checkOpen();
        if (value == null && !spec.allowNullValues()) {
            evict(key);
            return;
        }
        writeAt(physicalKey(key), value);
    }

    /** 写入已解析的物理 key；空值禁缓存时精确删除同一 key，供显式写入与回源写回复用。 */
    private <T> void writeAt(String physicalKey, T value) {
        if (value == null && !spec.allowNullValues()) {
            evictAt(physicalKey);
            return;
        }
        CacheEntry entry;
        Duration entryTtl;
        if (value == null) {
            entry = CacheEntry.nullSentinel();
            entryTtl = nullEntryTtl();
        } else {
            byte[] payload;
            try {
                payload = codec.encode(value);
            } catch (RuntimeException ex) {
                CacheCodecException failure = new CacheCodecException(ex);
                metrics.write(this, "failure");
                metrics.failure(this, "put");
                if (spec.failurePolicy() == CacheFailurePolicy.STRICT) {
                    throw failure;
                }
                // 不允许缓存的数据在 BEST_EFFORT 下只是放弃本次写入，绝不能写入失败值。
                return;
            }
            if (payload == null || payload.length == 0) {
                CacheCodecException failure = new CacheCodecException(null);
                metrics.write(this, "failure");
                metrics.failure(this, "put");
                if (spec.failurePolicy() == CacheFailurePolicy.STRICT) {
                    throw failure;
                }
                return;
            }
            entry = CacheEntry.value(payload);
            entryTtl = jitteredTtl();
        }
        try {
            backend.put(physicalKey, entry, entryTtl);
            metrics.write(this, "success");
        } catch (RuntimeException ex) {
            metrics.write(this, "failure");
            backendFailure("put", ex);
        }
    }

    /** {@inheritDoc} */
    @Override
    public boolean evict(CacheKey key) {
        checkOpen();
        return evictAt(physicalKey(key));
    }

    /** 按已解析的物理 key 精确失效，不在故障处理或提交回调中重新解析租户。 */
    private boolean evictAt(String physicalKey) {
        try {
            boolean removed = backend.evict(physicalKey);
            metrics.eviction(this, removed ? "success" : "miss");
            return removed;
        } catch (RuntimeException ex) {
            metrics.eviction(this, "failure");
            backendFailure("evict", ex);
            return false;
        }
    }

    /** {@inheritDoc} */
    @Override
    public void evictAfterCommit(CacheKey key) {
        checkOpen();
        Objects.requireNonNull(key, "key");
        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            // 注册时即冻结解析后的物理 key，提交回调不再读取可能已切换的租户上下文。
            String commitKey = physicalKey(key);
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                /** 已提交后的失效绝不反抛给业务事务。 */
                @Override
                public void afterCommit() {
                    evictFromCommit(commitKey);
                }
            });
            return;
        }
        evict(key);
    }

    /** {@inheritDoc} */
    @Override
    public <T> T getOrLoad(CacheKey key, Class<T> type, Supplier<? extends T> loader) {
        checkOpen();
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(loader, "loader");
        // 在读取缓存与调用 loader 之前只解析一次租户；读、回源合并、写回与删除都使用该物理 key。
        String physicalKey = physicalKey(key);
        CacheLookup<T> existing = readAt(physicalKey, type);
        if (existing.isHit()) {
            return existing.value().orElseThrow();
        }
        if (existing.isNullValue()) {
            return null;
        }
        CompletableFuture<Object> created = new CompletableFuture<>();
        CompletableFuture<Object> running = flights.putIfAbsent(physicalKey, created);
        if (running != null) {
            metrics.coalescedWait(this);
            return await(running, type);
        }
        try {
            return lead(physicalKey, type, loader, created);
        } finally {
            flights.remove(physicalKey, created);
        }
    }

    /** 主回源者完成加载与写回，并把同一结果或异常交给同批等待者。 */
    private <T> T lead(String physicalKey, Class<T> type,
                       Supplier<? extends T> loader, CompletableFuture<Object> flight) {
        try {
            T loaded = loader.get();
            if (loaded != null && !type.isInstance(loaded)) {
                throw new CacheTypeMismatchException(type);
            }
            writeAt(physicalKey, loaded);
            metrics.load(this, loaded == null ? "null" : "success");
            flight.complete(loaded);
            return loaded;
        } catch (Throwable failure) {
            metrics.load(this, "failure");
            flight.completeExceptionally(failure);
            if (failure instanceof Error error) {
                throw error;
            }
            if (failure instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new CacheException(com.snail.platform.framework.cache.CacheErrorCode.CACHE_UNAVAILABLE, failure);
        }
    }

    /** 等待已有回源结果；超时不取消共享任务，也不自行启动第二次回源。 */
    private <T> T await(CompletableFuture<Object> flight, Class<T> type) {
        Object value;
        try {
            value = flight.get(loadTimeoutNanos, TimeUnit.NANOSECONDS);
        } catch (TimeoutException ex) {
            throw new CacheTimeoutException(ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new CacheUnavailableException(ex);
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof Error error) {
                throw error;
            }
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new CacheUnavailableException(cause);
        }
        if (value != null && !type.isInstance(value)) {
            throw new CacheTypeMismatchException(type);
        }
        return type.cast(value);
    }

    /** 提交后回调内吞掉缓存故障，只记录不含 key 的日志并增加失败计数。 */
    private void evictFromCommit(String physicalKey) {
        if (closed.get()) {
            return;
        }
        try {
            // 提交后不能按降级策略静默吞掉失败：两种策略都消费异常并留下日志与指标。
            boolean removed = backend.evict(physicalKey);
            metrics.eviction(this, removed ? "success" : "miss");
        } catch (RuntimeException ex) {
            metrics.eviction(this, "failure");
            metrics.failure(this, "after_commit");
            LOG.warn("Cache eviction after commit failed: module={}, cache={}, provider={}, operation=after_commit, cause={}",
                    module, spec.name(), provider(), ex.getClass().getSimpleName());
        }
    }

    /** 将提供者运行时故障按策略处理；STRICT 转换并抛出，BEST_EFFORT 已记录后返回。 */
    private void backendFailure(String operation, RuntimeException ex) {
        metrics.failure(this, operation);
        if (spec.failurePolicy() == CacheFailurePolicy.STRICT) {
            if (ex instanceof CacheException cacheException) {
                throw cacheException;
            }
            throw new CacheUnavailableException(ex);
        }
    }

    /** 仅用受控 codec 解码，并把任意非预期异常统一为缓存编解码异常。 */
    private Object decode(byte[] payload) {
        try {
            Object value = codec.decode(payload);
            if (value == null) {
                throw new CacheCodecException(null);
            }
            return value;
        } catch (CacheCodecException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            throw new CacheCodecException(ex);
        }
    }

    /** 生成包含模块、命名空间、逻辑缓存和本次解析租户的物理 key。 */
    private String physicalKey(CacheKey key) {
        Objects.requireNonNull(key, "key");
        String tenant = scope.resolveTenant();
        String tenantSegment = tenant == null ? "g" : "t/" + CacheKey.encodeSegment(tenant);
        StringBuilder result = new StringBuilder(keyPrefix).append('/').append(tenantSegment);
        for (String segment : key.segments()) {
            result.append('/').append(CacheKey.encodeSegment(segment));
        }
        // 配置前缀与百分号编码结果均为 ASCII，因此字符数就是最终 UTF-8 字节数。
        if (result.length() > CacheKey.MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("encoded physical cache key is too long");
        }
        return result.toString();
    }

    /** 对正常值按规格施加不超过 TTL 10% 的随机提前过期。 */
    private Duration jitteredTtl() {
        long nanos = ttl.toNanos();
        double jitter = spec.ttlJitter();
        if (jitter > 0) {
            long maxReduction = (long) (nanos * jitter);
            if (maxReduction > 0) {
                long reduction;
                synchronized (random) {
                    reduction = random.nextLong(maxReduction + 1);
                }
                nanos -= reduction;
            }
        }
        return Duration.ofNanos(nanos);
    }

    /** 空值哨兵采用更短且无抖动的 TTL，确保后续数据可用时能更快刷新。 */
    private Duration nullEntryTtl() {
        Duration reduced = ttl.dividedBy(NULL_TTL_DIVISOR);
        Duration capped = reduced.compareTo(NULL_TTL_CAP) < 0 ? reduced : NULL_TTL_CAP;
        return capped.isZero() ? Duration.ofNanos(1) : capped;
    }

    /** 每次访问都检查关闭，防止管理器释放后继续写入。 */
    private void checkOpen() {
        if (closed.get()) {
            throw new CacheClosedException();
        }
    }

    /** {@inheritDoc} */
    @Override
    public String provider() {
        return backend.health().provider();
    }

    /** {@inheritDoc} */
    @Override
    public String module() {
        return module;
    }

    /** {@inheritDoc} */
    @Override
    public String cacheName() {
        return spec.name();
    }

    /** {@inheritDoc} */
    @Override
    public long estimatedSize() {
        return backend.estimatedSize();
    }

    /** {@inheritDoc} */
    @Override
    public long sizeEvictionCount() {
        return backend.sizeEvictionCount();
    }

    /** {@inheritDoc} */
    @Override
    public boolean closed() {
        return closed.get();
    }

    /** 幂等关闭：中止未完成等待者，释放本实例后端，不触碰其它缓存。 */
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        CacheClosedException failure = new CacheClosedException();
        flights.values().forEach(flight -> flight.completeExceptionally(failure));
        flights.clear();
        backend.close();
    }
}
