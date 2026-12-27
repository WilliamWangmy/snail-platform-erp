package com.snail.platform.iam.api.event;

import java.time.Instant;

/**
 * 密码变更事件载荷；不含密码与摘要，仅用于安全审计与强制下线通知。
 *
 * @param accountId 账号 ID
 * @param reason 变更原因编码（USER_CHANGE/ADMIN_RESET/POLICY_EXPIRED/COMPROMISED）
 * @param changedAt 变更完成时刻，UTC
 */
public record PasswordChangedPayload(
        Long accountId,
        String reason,
        Instant changedAt) {
}
