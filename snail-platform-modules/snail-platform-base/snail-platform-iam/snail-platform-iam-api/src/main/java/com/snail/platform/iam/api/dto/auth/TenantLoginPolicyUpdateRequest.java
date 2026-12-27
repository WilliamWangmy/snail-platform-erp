package com.snail.platform.iam.api.dto.auth;

import jakarta.validation.constraints.NotNull;

/**
 * 租户登录策略更新请求（PATCH /tenants/{id}/login-policy，须 iam:sso:manage）。
 *
 * @param localLoginEnabled 是否允许账号密码本地登录
 */
public record TenantLoginPolicyUpdateRequest(@NotNull Boolean localLoginEnabled) {
}
