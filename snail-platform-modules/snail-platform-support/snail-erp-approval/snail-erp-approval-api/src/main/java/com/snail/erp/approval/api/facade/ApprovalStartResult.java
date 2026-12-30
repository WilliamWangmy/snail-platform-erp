package com.snail.erp.approval.api.facade;

/** 发起审批结果；created=false 表示幂等命中或返回已存在的运行中实例。 */
public record ApprovalStartResult(
        String instanceId,
        String processInstanceId,
        String status,
        boolean created) {
}
