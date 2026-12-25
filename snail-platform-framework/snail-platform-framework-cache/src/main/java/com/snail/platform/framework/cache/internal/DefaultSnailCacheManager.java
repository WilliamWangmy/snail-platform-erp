package com.snail.platform.framework.cache.internal;

import com.snail.platform.framework.cache.CacheClosedException;
import com.snail.platform.framework.cache.CacheConfigurationException;
import com.snail.platform.framework.cache.CacheKey;
import com.snail.platform.framework.cache.CacheScope;
import com.snail.platform.framework.cache.CacheSpec;
import com.snail.platform.framework.cache.SnailCache;
import com.snail.platform.framework.cache.SnailCacheManager;
import com.snail.platform.framework.cache.local.LocalCacheBackendFactory;
import com.snail.platform.framework.core.clock.SnailClock;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.random.RandomGenerator;

/**
 * 默认管理器：解析默认规格、保证同身份同配置复用，并统一关闭所拥有的缓存。
 *
 * <p>所有缓存共用提供者连接或时钟，但每个逻辑缓存有独立后端与容量。
 * 运行时不允许用同一身份替换 TTL、策略、codec 等规格。</p>
 */
public final class DefaultSnailCacheManager implements SnailCacheManager, CacheManagerInternal {

    /** 管理器默认配置。 */
    private final CacheManagerSettings settings;
    /** 统一时钟。 */
    private final SnailClock clock;
    /** 写入抖动随机源。 */
    private final RandomGenerator random;
    /** 提供者工厂。 */
    private final CacheBackendFactory backendFactory;
    /** 可延后安装的观测分发器。 */
    private final CacheMetricsDispatcher metrics = new CacheMetricsDispatcher();
    /** 已创建实例，以范围、逻辑名和版本隔离。 */
    private final Map<Identity, DefaultSnailCache> caches = new HashMap<>();
    /** 串行化创建、指标安装与关闭，避免重复注册 gauge 或半关闭状态。 */
    private final Object lifecycleLock = new Object();
    /** 管理器是否已关闭。 */
    private volatile boolean closed;

    /**
     * @param backendFactory 提供者工厂
     * @param settings 默认配置
     * @param clock 统一时钟
     * @param random 抖动随机源
     */
    public DefaultSnailCacheManager(CacheBackendFactory backendFactory, CacheManagerSettings settings,
                                    SnailClock clock, RandomGenerator random) {
        this.backendFactory = Objects.requireNonNull(backendFactory, "backendFactory");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.random = Objects.requireNonNull(random, "random");
    }

    /**
     * 创建本地管理器，使用默认随机种子源。
     *
     * @param settings 默认配置
     * @param clock 统一时钟
     * @return 本地管理器
     */
    public static DefaultSnailCacheManager local(CacheManagerSettings settings, SnailClock clock) {
        return local(settings, clock, new Random());
    }

    /**
     * 创建测试可注入随机源的本地管理器。
     *
     * @param settings 默认配置
     * @param clock 统一时钟
     * @param random 抖动随机源
     * @return 本地管理器
     */
    public static DefaultSnailCacheManager local(CacheManagerSettings settings, SnailClock clock,
                                                 RandomGenerator random) {
        return new DefaultSnailCacheManager(
                new LocalCacheBackendFactory(settings.defaultMaximumSize(), settings.statistics(), clock),
                settings, clock, random);
    }

    /** {@inheritDoc} */
    @Override
    public SnailCache getCache(CacheScope scope, CacheSpec spec) {
        Objects.requireNonNull(scope, "scope");
        Objects.requireNonNull(spec, "spec");
        Duration ttl = spec.ttl().orElse(settings.defaultTtl());
        int maximumSize = spec.maximumSize().orElse(settings.defaultMaximumSize());
        if (ttl.isZero() || ttl.isNegative() || ttl.compareTo(Duration.ofDays(365)) > 0) {
            throw new IllegalArgumentException("effective ttl must be positive and at most 365 days");
        }
        Identity identity = new Identity(scope, spec.name(), spec.version());
        synchronized (lifecycleLock) {
            checkOpen();
            DefaultSnailCache existing = caches.get(identity);
            if (existing != null) {
                if (existing.spec().equals(spec)) {
                    return existing;
                }
                throw new CacheConfigurationException(
                        new IllegalArgumentException("conflicting specification for the same cache identity"));
            }
            String prefix = settings.keyPrefix() + '/' + CacheKey.encodeSegment(scope.module()) + '/'
                    + CacheKey.encodeSegment(scope.namespace()) + '/'
                    + CacheKey.encodeSegment(spec.name()) + '/' + CacheKey.encodeSegment(spec.version());
            CacheBackend backend = backendFactory.create(prefix);
            DefaultSnailCache created;
            try {
                created = new DefaultSnailCache(scope, spec, ttl, prefix, backend, metrics, random);
            } catch (RuntimeException ex) {
                backend.close();
                throw ex;
            }
            caches.put(identity, created);
            metrics.registerCache(created);
            return created;
        }
    }

    /** {@inheritDoc} */
    @Override
    public void addMetricsSink(CacheMetrics sink) {
        Objects.requireNonNull(sink, "sink");
        synchronized (lifecycleLock) {
            checkOpen();
            metrics.addSink(sink);
            caches.values().forEach(metrics::registerCache);
        }
    }

    /** {@inheritDoc} */
    @Override
    public CacheHealth health() {
        if (closed) {
            return new CacheHealth(false, backendFactory.provider());
        }
        return backendFactory.health();
    }

    /** {@inheritDoc} */
    @Override
    public void close() {
        synchronized (lifecycleLock) {
            if (closed) {
                return;
            }
            closed = true;
            caches.values().forEach(DefaultSnailCache::close);
            caches.clear();
            backendFactory.close();
        }
    }

    /** 生命周期入口的统一关闭检查。 */
    private void checkOpen() {
        if (closed) {
            throw new CacheClosedException();
        }
    }

    /**
     * 同一逻辑缓存的不可变身份，不包含可解析租户值，动态范围由 scope 身份表示。
     *
     * @param scope 隔离范围
     * @param name 缓存名
     * @param version 缓存版本
     */
    private record Identity(CacheScope scope, String name, String version) {
    }
}
