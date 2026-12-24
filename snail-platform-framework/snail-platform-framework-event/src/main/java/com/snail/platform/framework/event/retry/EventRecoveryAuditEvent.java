package com.snail.platform.framework.event.retry;

import java.time.Instant;

/**
 * 一次死信治理尝试的审计记录，不包含事件载荷或异常原文。
 *
 * @param actor 经授权的操作者
 * @param producerModule 生产者模块
 * @param consumerName 消费者名称
 * @param eventId 事件 id
 * @param action 操作类型
 * @param reason 受控原因说明
 * @param occurredAt 操作 UTC 时刻
 * @param succeeded 状态是否实际变更
 */
public record EventRecoveryAuditEvent(
        EventRecoveryActor actor,
        String producerModule,
        String consumerName,
        String eventId,
        EventRecoveryAction action,
        String reason,
        Instant occurredAt,
        boolean succeeded) {
}
