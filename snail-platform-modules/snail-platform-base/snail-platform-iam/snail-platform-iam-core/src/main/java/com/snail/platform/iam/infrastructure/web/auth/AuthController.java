package com.snail.platform.iam.infrastructure.web.auth;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.permission.NoPermissionRequired;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.iam.api.dto.auth.CallbackRequest;
import com.snail.platform.iam.api.dto.auth.CallbackResponse;
import com.snail.platform.iam.api.dto.auth.LoginMethodsResponse;
import com.snail.platform.iam.api.dto.auth.LoginRequest;
import com.snail.platform.iam.api.dto.auth.LoginResponse;
import com.snail.platform.iam.api.dto.auth.LoginUrlResponse;
import com.snail.platform.iam.api.dto.auth.LogoutRequest;
import com.snail.platform.iam.api.dto.auth.MeView;
import com.snail.platform.iam.application.auth.AuthApplicationService;
import com.snail.platform.iam.application.auth.PasswordLoginService;
import com.snail.platform.iam.application.tenant.TenantLoginPolicyService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证入口控制器：login-url / callback / logout / login / login-methods 位于 permit-paths
 * 不声明权限码；/auth/me 为 authenticated-self（详细设计 §7.1 / §7.3）。
 */
@RestController
@RequestMapping("/api/v1/iam/auth")
public class AuthController {

    /** 认证应用服务。 */
    private final AuthApplicationService auth;
    /** 账号密码登录应用服务。 */
    private final PasswordLoginService passwordLogin;
    /** 租户登录策略服务，模式发现用。 */
    private final TenantLoginPolicyService policyService;
    /** 只读安全上下文门面，取当前登录人；安全关闭时无 Bean，容忍缺失。 */
    private final ObjectProvider<SecurityContextFacade> securityContexts;

    /**
     * 创建认证控制器。
     *
     * @param auth 认证应用服务
     * @param passwordLogin 账号密码登录应用服务
     * @param policyService 租户登录策略服务
     * @param securityContexts 安全上下文门面提供者
     */
    public AuthController(AuthApplicationService auth,
                          PasswordLoginService passwordLogin,
                          TenantLoginPolicyService policyService,
                          ObjectProvider<SecurityContextFacade> securityContexts) {
        this.auth = auth;
        this.passwordLogin = passwordLogin;
        this.policyService = policyService;
        this.securityContexts = securityContexts;
    }

    /**
     * 生成 Keycloak 授权 URL 与 PKCE 会话引用。
     *
     * <p>GET /api/v1/iam/auth/login-url（permit）。</p>
     *
     * @param clientId 客户端标识
     * @param redirectUri 回调地址（精确白名单）
     * @return 授权 URL 与 sessionRef
     */
    @NoPermissionRequired
    @GetMapping("/login-url")
    public ApiResponse<LoginUrlResponse> loginUrl(@RequestParam String clientId,
                                                  @RequestParam String redirectUri) {
        return ApiResponse.success(auth.buildLoginUrl(clientId, redirectUri));
    }

    /**
     * 账号密码登录：租户消歧 + 登录状态机 + 平台令牌签发。
     *
     * <p>POST /api/v1/iam/auth/login（permit）；登录为认证动作，不适用 Idempotency-Key。</p>
     *
     * @param request 登录请求
     * @param httpRequest 原始请求，客户端 IP 摘要审计用
     * @return 登录响应（accessToken / mustChangePassword）
     */
    @NoPermissionRequired
    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request,
                                            HttpServletRequest httpRequest) {
        return ApiResponse.success(passwordLogin.login(request, clientIp(httpRequest)));
    }

    /**
     * 登录模式发现：前端登录页据此动态渲染可用登录方式。
     *
     * <p>GET /api/v1/iam/auth/login-methods（permit）；未知租户返回空清单。</p>
     *
     * @param tenantCode 租户编码，可选
     * @return 可用模式清单
     */
    @NoPermissionRequired
    @GetMapping("/login-methods")
    public ApiResponse<LoginMethodsResponse> loginMethods(@RequestParam(required = false) String tenantCode) {
        return ApiResponse.success(policyService.loginMethods(tenantCode));
    }

    /**
     * 登录回调：消费 PKCE 会话并对账账号状态。
     *
     * <p>POST /api/v1/iam/auth/callback（permit）。</p>
     *
     * @param request 回调请求
     * @return 对账结果
     */
    @NoPermissionRequired
    @PostMapping("/callback")
    public ApiResponse<CallbackResponse> callback(@Valid @RequestBody CallbackRequest request) {
        return ApiResponse.success(auth.callback(request));
    }

    /**
     * 登出：标记会话终态并返回 Keycloak end_session URL。
     *
     * <p>POST /api/v1/iam/auth/logout（permit）。</p>
     *
     * @param request 登出请求
     * @return end_session URL
     */
    @NoPermissionRequired
    @PostMapping("/logout")
    public ApiResponse<String> logout(@Valid @RequestBody LogoutRequest request) {
        return ApiResponse.success(auth.logout(request));
    }

    /**
     * 当前主体视图（authenticated-self：框架校验令牌后取主体）。
     *
     * <p>GET /api/v1/iam/auth/me（认证即可）。</p>
     *
     * @return 主体视图
     */
    @NoPermissionRequired
    @GetMapping("/me")
    public ApiResponse<MeView> me() {
        // 经安全门面取不可变主体；主体缺失（未认证或安全关闭）一律拒绝，不做强转
        SecurityContextFacade facade = securityContexts.getIfAvailable();
        PlatformPrincipal principal = facade == null ? null
                : facade.currentPrincipal().orElse(null);
        if (principal == null) {
            throw BizException.unauthorized();
        }
        return ApiResponse.success(auth.me(principal));
    }

    /**
     * 提取客户端 IP 摘要：优先 X-Forwarded-For 首段，回退远端地址。
     *
     * @param request 原始请求
     * @return 客户端 IP
     */
    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
