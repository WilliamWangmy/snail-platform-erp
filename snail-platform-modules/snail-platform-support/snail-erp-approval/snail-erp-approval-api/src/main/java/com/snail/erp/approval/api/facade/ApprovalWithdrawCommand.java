package com.snail.erp.approval.api.facade;

/** 发起人撤回命令。 */
public record ApprovalWithdrawCommand(String instanceId, String reason) {
}
