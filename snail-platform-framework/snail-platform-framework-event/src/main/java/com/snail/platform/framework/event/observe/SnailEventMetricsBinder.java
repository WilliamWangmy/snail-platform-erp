package com.snail.platform.framework.event.observe;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.util.Objects;

/**
 * 将各事件模块的持久化投递积压绑定到 Micrometer；标签只包含模块 id，不使用事件 id、聚合 id 或租户 id。
 */
public final class SnailEventMetricsBinder implements MeterBinder {

    /** 提供按模块短期缓存的投递积压快照。 */
    private final EventBacklogMonitor monitor;

    /**
     * 创建积压指标绑定器。
     *
     * @param monitor 投递积压监视器
     */
    public SnailEventMetricsBinder(EventBacklogMonitor monitor) {
        this.monitor = Objects.requireNonNull(monitor, "monitor");
    }

    /**
     * 注册 PENDING、RETRY_WAIT、PROCESSING、DEAD、SKIPPED 计数及最老待处理/处理中任务年龄 gauge。
     *
     * @param registry 指标注册表
     */
    @Override
    public void bindTo(MeterRegistry registry) {
        for (String moduleId : monitor.moduleIds()) {
            for (String state : new String[]{"PENDING", "RETRY_WAIT", "PROCESSING", "DEAD", "SKIPPED"}) {
                Gauge.builder("snail.event.deliveries", monitor,
                                source -> source.count(moduleId, state))
                        .tags("module", moduleId, "state", state)
                        .description("Persisted event deliveries by module and state")
                        .register(registry);
            }
            Gauge.builder("snail.event.deliveries.oldest.age", monitor,
                            source -> source.ageSeconds(moduleId, false))
                    .tags("module", moduleId, "state", "PENDING_OR_RETRY_WAIT")
                    .description("Age in seconds of the oldest pending event delivery")
                    .register(registry);
            Gauge.builder("snail.event.deliveries.oldest.age", monitor,
                            source -> source.ageSeconds(moduleId, true))
                    .tags("module", moduleId, "state", "PROCESSING")
                    .description("Age in seconds of the oldest processing event delivery")
                    .register(registry);
        }
    }
}
