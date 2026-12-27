package com.snail.platform.iam.infrastructure.web.auth;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.iam.api.dto.auth.CallbackRequest;
import com.snail.platform.iam.api.dto.auth.CallbackResponse;
import com.snail.platform.iam.api.dto.auth.LoginUrlResponse;
import com.snail.platform.iam.api.dto.auth.LogoutRequest;
import com.snail.platform.iam.api.dto.auth.MeView;
import com.snail.platform.iam.application.auth.AuthApplicationService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证入口控制器：login-url / callback / logout 位于 permit-paths 不声明权限码；
 * /auth/me 为 authenticated-self（详细设计 §7.1 / §7.3）。
 */
@RestController
@RequestMapping("/api/v1/iam/auth")
public class AuthController {

    /** 认证应用服务。 */
    private final AuthApplicationService auth;
    /** 只读安全上下文门面，取当前登录人；安全关闭时无 Bean，容忍缺失。 */
    private final ObjectProvider<SecurityContextFacade> securityContexts;

    /**
     * 创建认证控制器。
     *
     * @param auth 认证应用服务
     * @param securityContexts 安全上下文门面提供者
     */
    public AuthController(AuthApplicationService auth,
                          ObjectProvider<SecurityContextFacade> securityContexts) {
        this.auth = auth;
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
    @GetMapping("/login-url")
    public ApiResponse<LoginUrlResponse> loginUrl(@RequestParam String clientId,
                                                  @RequestParam String redirectUri) {
        return ApiResponse.success(auth.buildLoginUrl(clientId, redirectUri));
    }

    /**
     * 登录回调：消费 PKCE 会话并对账账号状态。
     *
     * <p>POST /api/v1/iam/auth/callback（permit）。</p>
     *
     * @param request 回调请求
     * @return 对账结果
     */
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
}
