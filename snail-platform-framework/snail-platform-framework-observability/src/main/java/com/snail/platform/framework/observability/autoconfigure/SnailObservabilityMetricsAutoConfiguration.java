package com.snail.platform.framework.observability.autoconfigure;

import com.snail.platform.framework.observability.config.SnailObservabilityProperties;
import com.snail.platform.framework.observability.metrics.SnailMetrics;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnSingleCandidate;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * 指标辅助的条件装配：类路径存在 Micrometer 且容器已有唯一主注册表时，才暴露低基数指标入口。
 *
 * <p>排在 Boot 指标注册表装配之后，确保框架默认或导出的注册表已定义；不创建、不替换注册表。</p>
 */
@AutoConfiguration(after = SnailObservabilityAutoConfiguration.class, afterName = {
        "org.springframework.boot.micrometer.metrics.autoconfigure.CompositeMeterRegistryAutoConfiguration",
        "org.springframework.boot.micrometer.metrics.autoconfigure.MetricsAutoConfiguration"
})
@ConditionalOnClass(MeterRegistry.class)
@ConditionalOnProperty(prefix = SnailObservabilityProperties.PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnProperty(prefix = SnailObservabilityProperties.PREFIX + ".metrics", name = "enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnBean(MeterRegistry.class)
@ConditionalOnSingleCandidate(MeterRegistry.class)
@EnableConfigurationProperties(SnailObservabilityProperties.class)
public class SnailObservabilityMetricsAutoConfiguration {

    /**
     * 注册指标辅助并绑定逻辑服务名作为常量 service 标签；用户已有同类型 Bean 时不覆盖。
     *
     * @param registry 应用已有的指标注册表
     * @param properties 已绑定配置
     * @param environment 用于按回退顺序解析 spring.application.name
     * @return 低基数指标辅助
     */
    @Bean
    @ConditionalOnMissingBean
    public SnailMetrics snailMetrics(MeterRegistry registry, SnailObservabilityProperties properties, Environment environment) {
        String serviceName = properties.resolveServiceName(environment.getProperty("spring.application.name"));
        return new SnailMetrics(registry, serviceName);
    }
}
