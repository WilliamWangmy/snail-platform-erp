package com.snail.platform.iam.api.dto.auth;

/**
 * 租户登录策略视图（GET /tenants/{id}/login-policy）。
 *
 * @param tenantId 租户 ID
 * @param localLoginEnabled 是否允许账号密码本地登录
 * @param version 租户行乐观锁版本
 */
public record LoginPolicyView(long tenantId, boolean localLoginEnabled, int version) {
}
