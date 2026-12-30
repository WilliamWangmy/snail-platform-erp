package com.snail.erp.approval.api.client;

/** 管理员或业务取消终止命令。 */
public record ApprovalTerminateCommand(String instanceId, String reason) {
}
