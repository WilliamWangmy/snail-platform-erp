package com.snail.platform.framework.event;

import java.time.Instant;

/**
 * 领域事件信封，字段口径与设计文档 5.3 节保持一致。
 */
public record EventEnvelope<T>(
        String eventId,
        String eventType,
        int version,
        Instant occurredAt,
        String traceId,
        String aggregateId,
        T payload) {
}
