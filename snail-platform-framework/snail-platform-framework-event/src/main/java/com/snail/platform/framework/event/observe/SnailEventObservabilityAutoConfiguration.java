package com.snail.platform.framework.event.observe;

import com.snail.platform.framework.event.config.EventModuleResourcesProvider;
import com.snail.platform.framework.event.config.SnailEventAutoConfiguration;
import com.snail.platform.framework.event.relay.OutboxRelay;
import com.snail.platform.framework.event.relay.OutboxRelayWorker;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.context.annotation.Bean;

/**
 * 可选的 framework-event 观测装配；只有类路径同时存在 Actuator 健康接口与 Micrometer，且事件模块已装配时生效。
 */
@AutoConfiguration(after = SnailEventAutoConfiguration.class)
@ConditionalOnClass({HealthIndicator.class, MeterRegistry.class})
@ConditionalOnBean(EventModuleResourcesProvider.class)
@ConditionalOnProperty(prefix = "snail.event", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SnailEventObservabilityAutoConfiguration {

    /**
     * 注册带短期缓存的模块投递积压监视器。
     *
     * @param provider 模块资源
     * @param clock 时钟
     * @return 投递积压监视器
     */
    @Bean
    @ConditionalOnMissingBean
    public EventBacklogMonitor eventBacklogMonitor(EventModuleResourcesProvider provider, Clock clock) {
        return new EventBacklogMonitor(provider, clock);
    }

    /**
     * 注册各模块投递状态与最老任务年龄的 Micrometer 指标。
     *
     * @param monitor 投递积压监视器
     * @return 指标绑定器
     */
    @Bean
    @ConditionalOnMissingBean
    public SnailEventMetricsBinder snailEventMetricsBinder(EventBacklogMonitor monitor) {
        return new SnailEventMetricsBinder(monitor);
    }

    /**
     * 注册事件模块健康检查器。
     *
     * @param monitor 投递积压监视器
     * @param relay 可选中继
     * @param worker 可选轮询工作器
     * @return 健康检查器
     */
    @Bean
    @ConditionalOnMissingBean
    public SnailEventHealthIndicator snailEventHealthIndicator(
            EventBacklogMonitor monitor,
            ObjectProvider<OutboxRelay> relay,
            ObjectProvider<OutboxRelayWorker> worker) {
        return new SnailEventHealthIndicator(monitor, relay, worker);
    }
}
