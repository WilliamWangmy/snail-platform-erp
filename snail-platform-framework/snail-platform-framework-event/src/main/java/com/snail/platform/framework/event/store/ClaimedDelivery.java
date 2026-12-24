package com.snail.platform.framework.event.store;

import com.snail.platform.framework.event.EventScope;
import java.time.Instant;

/**
 * 已领取投递任务的完整数据库快照。
 */
public record ClaimedDelivery(
        String eventId,
        String consumerName,
        String aggregateId,
        int attemptCount,
        String leaseOwner,
        Instant leaseUntil,
        String producerModule,
        String eventType,
        int eventVersion,
        EventScope scope,
        Long tenantId,
        String traceId,
        String locale,
        Instant occurredAt,
        String payloadJson) {
}
