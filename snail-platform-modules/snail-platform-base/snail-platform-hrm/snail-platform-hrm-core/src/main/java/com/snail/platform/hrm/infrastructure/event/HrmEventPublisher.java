package com.snail.platform.hrm.infrastructure.event;

import com.snail.platform.framework.core.clock.SnailClock;
import com.snail.platform.framework.core.clock.SystemSnailClock;
import com.snail.platform.framework.event.EventEnvelope;
import com.snail.platform.framework.event.EventScope;
import com.snail.platform.framework.event.publish.EventPublisherFactory;
import com.snail.platform.hrm.config.HrmModule;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * HRM 领域事件发布适配：在业务事务内通过框架 Outbox 发布租户事件，载荷不接受敏感资料。
 */
@Component
public class HrmEventPublisher {

    /** 框架事件发布器工厂，禁用框架事件时为空。 */
    private final ObjectProvider<EventPublisherFactory> publisherFactories;
    /** 统一时钟。 */
    private final SnailClock clock;

    /**
     * 创建事件发布适配器。
     *
     * @param publisherFactories 框架事件发布器工厂
     * @param clockProvider 统一时钟
     */
    public HrmEventPublisher(ObjectProvider<EventPublisherFactory> publisherFactories,
                             ObjectProvider<SnailClock> clockProvider) {
        this.publisherFactories = publisherFactories;
        SnailClock available = clockProvider.getIfAvailable();
        this.clock = available == null ? SystemSnailClock.INSTANCE : available;
    }

    /**
     * 以当前时刻发布 HRM 租户事件；发布器必须在当前 HRM 模块读写事务中可用。
     *
     * @param eventType 事件类型
     * @param tenantId 可信租户 ID
     * @param aggregateId 聚合根 ID（组织/岗位/员工主键字符串）
     * @param payload 事件载荷
     */
    public void publish(String eventType, Long tenantId, Long aggregateId, Object payload) {
        publish(eventType, tenantId, aggregateId, payload, clock.now());
    }

    /**
     * 以指定发生时刻发布事件；用于异动事件与流水创建时刻保持一致。
     *
     * @param eventType 事件类型
     * @param tenantId 可信租户 ID
     * @param aggregateId 聚合根 ID
     * @param payload 事件载荷
     * @param occurredAt 发生时刻
     */
    public void publish(String eventType, Long tenantId, Long aggregateId, Object payload, Instant occurredAt) {
        EventPublisherFactory factory = publisherFactories.getIfAvailable();
        if (factory == null) {
            // framework-event 显式禁用时允许业务事务独立运行；启用时由 forModule 严格绑定 HRM 模块。
            return;
        }
        Instant effectiveOccurredAt = occurredAt == null ? clock.now() : occurredAt;
        EventEnvelope<Object> envelope = new EventEnvelope<>(
                UUID.randomUUID().toString(),
                eventType,
                1,
                effectiveOccurredAt,
                EventScope.TENANT,
                tenantId,
                null,
                null,
                String.valueOf(aggregateId),
                payload);
        factory.forModule(HrmModule.MODULE_ID).publish(envelope);
    }
}
