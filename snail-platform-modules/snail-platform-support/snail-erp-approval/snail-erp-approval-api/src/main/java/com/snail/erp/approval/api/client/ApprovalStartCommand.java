package com.snail.erp.approval.api.client;

import java.util.Map;

/**
 * 业务发起审批命令。
 *
 * <p>租户、发起人与权限由审批服务端安全上下文确定。</p>
 */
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
