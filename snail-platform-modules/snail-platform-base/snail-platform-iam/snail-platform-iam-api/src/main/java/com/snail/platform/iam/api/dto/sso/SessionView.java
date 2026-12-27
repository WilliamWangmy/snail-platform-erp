package com.snail.platform.iam.api.dto.sso;

import java.time.Instant;

/**
 * 会话摘要视图。
 *
 * @param id 会话 ID
 * @param accountId 账号 ID
 * @param sid Keycloak 会话标识
 * @param clientId 客户端标识
 * @param status 状态
 * @param expiresAt 过期时刻
 */
public record SessionView(Long id, Long accountId, String sid, String clientId, String status, Instant expiresAt) {
}
