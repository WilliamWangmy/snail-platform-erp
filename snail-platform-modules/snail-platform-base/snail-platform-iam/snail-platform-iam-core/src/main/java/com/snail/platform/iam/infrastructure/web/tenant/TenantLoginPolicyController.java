package com.snail.platform.iam.infrastructure.web.tenant;

import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.error.CommonErrorCode;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.iam.api.dto.auth.LoginPolicyView;
import com.snail.platform.iam.api.dto.auth.TenantLoginPolicyUpdateRequest;
import com.snail.platform.iam.application.tenant.TenantLoginPolicyService;
import com.snail.platform.iam.config.IamTenantContext;
import jakarta.validation.Valid;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 租户登录策略控制器：本地登录开关的查询与变更（详细设计 §6.3）。
 */
@RestController
@RequestMapping("/api/v1/iam/tenants")
public class TenantLoginPolicyController {

    /** 租户登录策略服务。 */
    private final TenantLoginPolicyService policyService;
    /** 只读安全上下文门面，取操作者审计用；安全关闭时无 Bean，容忍缺失。 */
    private final ObjectProvider<SecurityContextFacade> securityContexts;
    /** 可信租户上下文，策略只能操作当前登录租户。 */
    private final IamTenantContext tenantContext;

    /**
     * 创建租户登录策略控制器。
     *
     * @param policyService 租户登录策略服务
     * @param securityContexts 安全上下文门面提供者
     * @param tenantContext 可信租户上下文
     */
    public TenantLoginPolicyController(TenantLoginPolicyService policyService,
                                       ObjectProvider<SecurityContextFacade> securityContexts,
                                       IamTenantContext tenantContext) {
        this.policyService = policyService;
        this.securityContexts = securityContexts;
        this.tenantContext = tenantContext;
    }

    /**
     * 查询租户登录策略。
     *
     * <p>GET /api/v1/iam/tenants/{id}/login-policy（iam:sso:manage）。</p>
     *
     * @param id 租户 ID
     * @return 策略视图
     */
    @GetMapping("/{id}/login-policy")
    @RequiresPermission("iam:sso:manage")
    public ApiResponse<LoginPolicyView> view(@PathVariable long id) {
        requireCurrentTenant(id);
        return ApiResponse.success(policyService.view(id));
    }

    /**
     * 更新租户本地登录开关；即时生效并写策略变更审计。
     *
     * <p>PATCH /api/v1/iam/tenants/{id}/login-policy（iam:sso:manage，高权须审计）。</p>
     *
     * @param id 租户 ID
     * @param request 策略更新请求
     * @return 更新后的版本号
     */
    @PatchMapping("/{id}/login-policy")
    @RequiresPermission("iam:sso:manage")
    public ApiResponse<Integer> update(@PathVariable long id,
                                       @Valid @RequestBody TenantLoginPolicyUpdateRequest request) {
        requireCurrentTenant(id);
        PlatformPrincipal operator = currentOperator();
        int version = policyService.updatePolicy(id, request.localLoginEnabled(),
                operator == null ? null : operator.userId(),
                operator == null ? "unknown" : operator.displayName());
        return ApiResponse.success(version);
    }

    /**
     * 校验目标租户与当前认证租户一致，阻止跨租户读取或修改登录策略。
     *
     * @param id 路径中的目标租户 ID
     */
    private void requireCurrentTenant(long id) {
        long currentTenantId = tenantContext.requireTenantId();
        if (currentTenantId != id) {
            throw new BizException(CommonErrorCode.FORBIDDEN);
        }
    }

    /**
     * 取当前操作主体；主体缺失时审计以 unknown 记录。
     *
     * @return 当前主体，可空
     */
    private PlatformPrincipal currentOperator() {
        SecurityContextFacade facade = securityContexts.getIfAvailable();
        return facade == null ? null : facade.currentPrincipal().orElse(null);
    }
}
