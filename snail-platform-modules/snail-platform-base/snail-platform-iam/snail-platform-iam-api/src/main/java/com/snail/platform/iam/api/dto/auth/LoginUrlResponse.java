package com.snail.platform.iam.api.dto.auth;

/**
 * 登录 URL 响应；服务端已将 state/nonce/PKCE verifier 存入 Redis 会话，
 * 仅返回不透明会话引用，不向 permit-path 调用方外发 verifier（V0.2 §3.3）。
 *
 * @param authorizationUrl Keycloak 授权端点完整 URL（含 client_id/redirect_uri/state/nonce/code_challenge）
 * @param sessionRef PKCE 会话引用，callback 时原样回传，单次有效
 * @param expiresIn 会话引用有效期（秒）
 */
public record LoginUrlResponse(
        String authorizationUrl,
        String sessionRef,
        long expiresIn) {
}
