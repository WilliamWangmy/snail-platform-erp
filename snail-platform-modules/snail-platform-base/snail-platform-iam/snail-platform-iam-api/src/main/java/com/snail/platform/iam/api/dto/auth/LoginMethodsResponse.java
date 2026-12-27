package com.snail.platform.iam.api.dto.auth;

import java.util.List;

/**
 * 租户可用登录模式清单；前端登录页据此动态渲染登录方式。
 *
 * @param tenantCode 查询的租户编码，未知租户为 null
 * @param methods 可用模式清单，未知租户返回空列表
 */
public record LoginMethodsResponse(String tenantCode, List<LoginMethod> methods) {

    /**
     * 单个登录模式的可用性描述。
     *
     * @param mode 模式标识：PASSWORD（账密）/ OIDC（SSO）
     * @param enabled 该租户是否可用
     * @param authorizationEndpoint 模式入口地址；PASSWORD 为登录端点，OIDC 为 login-url 端点，不可用时为 null
     */
    public record LoginMethod(String mode, boolean enabled, String authorizationEndpoint) {
    }
}
