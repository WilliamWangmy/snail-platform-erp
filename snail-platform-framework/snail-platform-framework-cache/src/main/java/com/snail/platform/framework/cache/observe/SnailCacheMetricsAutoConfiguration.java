package com.snail.platform.framework.cache.observe;

import com.snail.platform.framework.cache.SnailCacheManager;
import com.snail.platform.framework.cache.autoconfigure.SnailCacheAutoConfiguration;
import com.snail.platform.framework.cache.internal.CacheManagerInternal;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * 可选缓存指标装配；不存在 Micrometer、未启用缓存或业务自定义管理器时不生效。
 */
@AutoConfiguration(after = SnailCacheAutoConfiguration.class)
@ConditionalOnClass(MeterRegistry.class)
@ConditionalOnBean(name = "snailCacheManager")
@ConditionalOnProperty(prefix = "snail.cache", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SnailCacheMetricsAutoConfiguration {

    /**
     * 创建 Micrometer 出口；仅默认管理器支持内部观测安装，自定义实现不强行反射。
     *
     * @param manager 已创建的缓存管理器
     * @param registry 容器注册表
     * @return 指标出口
     */
    @Bean
    @ConditionalOnMissingBean(MicrometerCacheMetrics.class)
    @ConditionalOnBean(MeterRegistry.class)
    public MicrometerCacheMetrics snailCacheMetrics(SnailCacheManager manager, MeterRegistry registry) {
        MicrometerCacheMetrics metrics = new MicrometerCacheMetrics(registry);
        if (manager instanceof CacheManagerInternal internal) {
            internal.addMetricsSink(metrics);
        }
        return metrics;
    }
}
