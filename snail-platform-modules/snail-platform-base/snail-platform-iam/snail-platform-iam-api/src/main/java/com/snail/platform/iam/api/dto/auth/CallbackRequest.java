package com.snail.platform.iam.api.dto.auth;

import jakarta.validation.constraints.NotBlank;

/**
 * 登录回调请求；permit-path 端点，凭服务端 PKCE 会话完成授权码交换与账号对账。
 *
 * @param sessionRef login-url 返回的 PKCE 会话引用，单次有效
 * @param code Keycloak 返回的授权码
 * @param state 授权请求携带的 state，须与会话存储值一致
 * @param clientId 客户端标识，须与会话绑定值一致
 */
public record CallbackRequest(
        @NotBlank String sessionRef,
        @NotBlank String code,
        @NotBlank String state,
        @NotBlank String clientId) {
}
