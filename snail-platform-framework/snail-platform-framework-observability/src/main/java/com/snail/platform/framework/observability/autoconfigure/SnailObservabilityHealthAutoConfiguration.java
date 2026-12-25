package com.snail.platform.framework.observability.autoconfigure;

import com.snail.platform.framework.observability.config.SnailObservabilityProperties;
import com.snail.platform.framework.observability.health.SnailObservabilityHealthIndicator;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;

/**
 * 健康项的条件装配：仅当 Actuator 健康契约可用且开关开启时，注册只报告薄层状态的健康项。
 */
@AutoConfiguration(after = SnailObservabilityAutoConfiguration.class)
@ConditionalOnClass(HealthIndicator.class)
@ConditionalOnProperty(prefix = SnailObservabilityProperties.PREFIX, name = "enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnProperty(prefix = SnailObservabilityProperties.PREFIX + ".health", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(SnailObservabilityProperties.class)
public class SnailObservabilityHealthAutoConfiguration {

    /**
     * 注册薄健康项；用户已有同类型 Bean 时不覆盖，也不影响其他 HealthIndicator。
     *
     * @param properties 已绑定配置
     * @param environment 用于按回退顺序解析 spring.application.name
     * @return 只读的可观测性健康项
     */
    @Bean
    @ConditionalOnMissingBean
    public SnailObservabilityHealthIndicator snailObservabilityHealthIndicator(SnailObservabilityProperties properties,
                                                                             Environment environment) {
        String serviceName = properties.resolveServiceName(environment.getProperty("spring.application.name"));
        return new SnailObservabilityHealthIndicator(serviceName,
                properties.getLogging().isMaskEnabled(), properties.getMetrics().isEnabled());
    }
}
