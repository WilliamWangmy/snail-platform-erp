package com.snail.erp.approval.api.facade;

import java.util.Map;

/** 业务发起审批命令；租户与发起人由服务端安全上下文确定。 */
public record ApprovalStartCommand(
        String businessType,
        String businessKey,
        String businessTitle,
        String modelKey,
        Long definitionId,
        String idempotencyKey,
        Map<String, Object> variables,
        Map<String, Object> formData,
        String subjectSnapshot) {
}
