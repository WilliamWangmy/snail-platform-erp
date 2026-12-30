package com.snail.erp.approval.api.facade;

import java.time.Instant;

/** 审批状态快照，业务方据此更新自身单据状态。 */
public record ApprovalStatusView(
        String instanceId,
        String businessType,
        String businessKey,
        String status,
        String statusReason,
        String currentNodes,
        String startUserId,
        Instant startTime,
        Instant endTime) {
}
