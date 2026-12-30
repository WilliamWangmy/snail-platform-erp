package com.snail.erp.approval.api.event;

import java.time.Instant;

/** 审批领域事件信封，不携带业务明细与敏感变量。 */
public record ApprovalEvent(
        String eventId,
        Long tenantId,
        String instanceId,
        String businessType,
        String businessKey,
        ApprovalOutcome outcome,
        Instant occurredAt,
        int version,
        String traceId) {
}
