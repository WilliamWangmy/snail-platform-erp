package com.snail.platform.framework.data.observability;

import com.snail.platform.framework.data.DataAutoConfiguration;
import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;

/**
 * 可选的模块级数据源观测装配：类路径同时存在健康检查接口和 Micrometer，且容器已有模块数据源注册表时才生效。
 * 健康检查器与指标绑定器均只在容器缺少同类型 Bean 时注册。
 */
@AutoConfiguration(after = DataAutoConfiguration.class)
@ConditionalOnClass({HealthIndicator.class, MeterRegistry.class})
@ConditionalOnBean(ModuleDataSourceRegistry.class)
public class SnailDataObservabilityAutoConfiguration {

    /**
     * 注册按模块报告数据源可用性的健康检查器。
     *
     * @param dataSources 模块数据源注册表
     * @return 数据源健康检查器
     */
    @Bean
    @ConditionalOnMissingBean
    public SnailDataSourceHealthIndicator snailDataSourceHealthIndicator(ModuleDataSourceRegistry dataSources) {
        return new SnailDataSourceHealthIndicator(dataSources);
    }

    /**
     * 注册按模块区分连接池指标的 Micrometer 绑定器。
     *
     * @param dataSources 模块数据源注册表
     * @return 连接池指标绑定器
     */
    @Bean
    @ConditionalOnMissingBean
    public SnailDataPoolMetricsBinder snailDataPoolMetricsBinder(ModuleDataSourceRegistry dataSources) {
        return new SnailDataPoolMetricsBinder(dataSources);
    }
}
