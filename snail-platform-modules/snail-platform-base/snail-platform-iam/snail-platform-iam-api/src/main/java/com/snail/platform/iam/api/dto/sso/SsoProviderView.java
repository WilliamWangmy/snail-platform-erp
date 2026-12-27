package com.snail.platform.iam.api.dto.sso;

/**
 * SSO 提供方视图；密钥与端点机密不回显。
 *
 * @param code 提供方编码
 * @param providerType 提供方类型（OIDC/SAML/LDAP/CAS/WECHAT_WORK/DINGTALK/FEISHU/WECHAT_OPEN）
 * @param displayName 登录页展示名称
 * @param authorizationUrl 授权端点，可空
 * @param scopes 请求的 scope 列表，可空
 * @param status 启停状态（ENABLED/DISABLED）
 */
public record SsoProviderView(
        String code,
        String providerType,
        String displayName,
        String authorizationUrl,
        String scopes,
        String status) {
}
