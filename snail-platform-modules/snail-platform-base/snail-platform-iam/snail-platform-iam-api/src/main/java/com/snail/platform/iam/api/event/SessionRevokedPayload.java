package com.snail.platform.iam.api.event;

import java.time.Instant;

/**
 * 会话撤销事件载荷；用于前端登出通知与会话观测，sid 为 Keycloak 会话标识但不写入 JWT。
 *
 * @param accountId 账号 ID
 * @param sid Keycloak 会话标识
 * @param reason 撤销原因（USER_LOGOUT/SSO_LOGOUT/ADMIN_FORCE/EXPIRED）
 * @param occurredAt 发生时刻，UTC
 */
public record SessionRevokedPayload(
        Long accountId,
        String sid,
        String reason,
        Instant occurredAt) {
}
