package com.snail.platform.iam.api.event;

/**
 * 账号快照事件载荷；仅含稳定标识与状态码，订阅方按 accountId 关联，不依赖姓名或展示名。
 *
 * @param accountId 账号 ID
 * @param tenantId 租户 ID
 * @param status 账号状态编码（PENDING_ACTIVATION/ACTIVE/DISABLED/LOCKED）
 * @param accountType 账号类型编码（INTERNAL/EXTERNAL/SERVICE）
 * @param employeeId HRM 员工逻辑引用，可为空（外部/服务账号）
 */
public record AccountSnapshot(
        Long accountId,
        Long tenantId,
        String status,
        String accountType,
        Long employeeId) {
}
