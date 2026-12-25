package com.snail.platform.framework.cache.observe;

import com.snail.platform.framework.cache.internal.CacheGaugeSource;
import com.snail.platform.framework.cache.internal.CacheMetrics;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Tags;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 可选 Micrometer 适配器；标签仅包含 provider、模块、逻辑缓存及固定结果/操作桶。
 *
 * <p>绝不把租户、物理 key、业务值、异常消息放入标签，避免基数爆炸与敏感数据外泄。
 * Redis 不支持无扫描容量统计，因此不注册其条目数 gauge。</p>
 */
public final class MicrometerCacheMetrics implements CacheMetrics {

    /** 指标注册表。 */
    private final MeterRegistry registry;
    /** 已注册的 gauge 身份，防止动态安装时重复注册。 */
    private final Set<String> gauges = ConcurrentHashMap.newKeySet();

    /**
     * @param registry 容器提供的 Micrometer 注册表
     */
    public MicrometerCacheMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    /** @return 仅含低基数维度的公共标签 */
    private Tags tags(CacheGaugeSource source) {
        return Tags.of("provider", source.provider(), "module", source.module(), "cache", source.cacheName());
    }

    /** {@inheritDoc} */
    @Override
    public void hit(CacheGaugeSource source) {
        registry.counter("snail.cache.hits", tags(source)).increment();
    }

    /** {@inheritDoc} */
    @Override
    public void miss(CacheGaugeSource source) {
        registry.counter("snail.cache.misses", tags(source)).increment();
    }

    /** {@inheritDoc} */
    @Override
    public void load(CacheGaugeSource source, String result) {
        registry.counter("snail.cache.loads", tags(source).and("result", result)).increment();
    }

    /** {@inheritDoc} */
    @Override
    public void coalescedWait(CacheGaugeSource source) {
        registry.counter("snail.cache.coalesced.waits", tags(source)).increment();
    }

    /** {@inheritDoc} */
    @Override
    public void write(CacheGaugeSource source, String result) {
        registry.counter("snail.cache.writes", tags(source).and("result", result)).increment();
    }

    /** {@inheritDoc} */
    @Override
    public void eviction(CacheGaugeSource source, String result) {
        registry.counter("snail.cache.evictions", tags(source).and("result", result)).increment();
    }

    /** {@inheritDoc} */
    @Override
    public void failure(CacheGaugeSource source, String operation) {
        registry.counter("snail.cache.failures", tags(source).and("operation", operation)).increment();
    }

    /** {@inheritDoc} */
    @Override
    public void registerCache(CacheGaugeSource source) {
        String identity = source.provider() + '|' + source.module() + '|' + source.cacheName();
        if (!gauges.add(identity) || source.estimatedSize() < 0) {
            return;
        }
        Tags labels = tags(source);
        Gauge.builder("snail.cache.local.entries", source,
                        current -> current.closed() ? 0d : Math.max(0L, current.estimatedSize()))
                .tags(labels).strongReference(true).register(registry);
        if (source.sizeEvictionCount() >= 0) {
            Gauge.builder("snail.cache.local.size.evictions", source,
                            current -> Math.max(0L, current.sizeEvictionCount()))
                    .tags(labels).strongReference(true).register(registry);
        }
    }
}
