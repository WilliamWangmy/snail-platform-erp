package com.snail.platform.iam.api.dto.auth;

import jakarta.validation.constraints.NotBlank;

/**
 * 登出请求；postLogoutRedirectUri 必须命中 iam_client 白名单（详细设计 §6.5）。
 *
 * @param sid Keycloak 会话标识，可空（优先用 idTokenHint 定位）
 * @param idTokenHint 登出时携带的 id_token，可空
 * @param postLogoutRedirectUri 登出后跳转地址，须命中客户端白名单
 */
public record LogoutRequest(String sid, String idTokenHint, @NotBlank String postLogoutRedirectUri) {
}
