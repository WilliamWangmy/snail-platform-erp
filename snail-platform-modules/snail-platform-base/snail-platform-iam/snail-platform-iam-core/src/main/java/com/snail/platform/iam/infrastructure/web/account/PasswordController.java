package com.snail.platform.iam.infrastructure.web.account;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import org.springframework.beans.factory.ObjectProvider;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.framework.web.operationlog.OperationLog;
import com.snail.platform.iam.api.dto.password.PasswordChangeRequest;
import com.snail.platform.iam.api.dto.password.PasswordResetRequest;
import com.snail.platform.iam.application.account.AccountApplicationService;
import com.snail.platform.iam.application.account.CredentialApplicationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 密码接口：本人改密为 authenticated-self（不声明权限码，校验 uid 归属）；
 * 管理员重置为高权限码端点（详细设计 §7.1/§7.3）。
 */
@RestController
@RequestMapping("/api/v1/iam")
public class PasswordController {

    /** 凭据应用服务。 */
    private final CredentialApplicationService credentials;
    /** 账号应用服务：首次改密成功后联动激活。 */
    private final AccountApplicationService accounts;
    /** 只读安全上下文门面，取当前登录人；安全关闭时无 Bean，容忍缺失。 */
    private final ObjectProvider<SecurityContextFacade> securityContexts;

    /**
     * 创建密码控制器。
     *
     * @param credentials 凭据应用服务
     * @param accounts 账号应用服务
     * @param securityContexts 安全上下文门面提供者
     */
    public PasswordController(CredentialApplicationService credentials,
                              AccountApplicationService accounts,
                              ObjectProvider<SecurityContextFacade> securityContexts) {
        this.credentials = credentials;
        this.accounts = accounts;
        this.securityContexts = securityContexts;
    }

    /**
     * 本人改密：校验令牌 uid 与目标账号一致后执行改密状态机。
     *
     * <p>POST /api/v1/iam/account/{accountId}/password/change（authenticated-self，permissions 空集令牌亦可调用）。</p>
     *
     * @param accountId 目标账号 ID
     * @param request 改密请求
     * @return 成功响应
     */
    @PostMapping("/account/{accountId}/password/change")
    @OperationLog(module = "iam", action = "password:change", targetType = "Account", targetSpEL = "#a0")
    public ApiResponse<Void> change(@PathVariable long accountId, @Valid @RequestBody PasswordChangeRequest request) {
        // authenticated-self：上下文缺失或令牌 uid 与目标账号不一致一律拒绝，跨账号改密无入口
        SecurityContextFacade facade = securityContexts.getIfAvailable();
        Long userId = facade == null ? null : facade.currentPrincipal().map(p -> p.userId()).orElse(null);
        if (userId == null || userId != accountId) {
            throw BizException.forbidden();
        }
        credentials.changePassword(accountId, request.oldPassword(), request.newPassword());
        // 首次改密成功即激活账号：PENDING_ACTIVATION → ACTIVE（幂等，详细设计 §6.1）
        accounts.activateIfPending(accountId);
        return ApiResponse.success();
    }

    /**
     * 管理员重置密码：生成一次性临时密码并置 ADMIN_RESET 强改密标记。
     *
     * <p>POST /api/v1/iam/admin/accounts/{id}/password/reset，权限 iam:credential:reset。</p>
     *
     * @param id 账号 ID
     * @return 一次性临时密码（仅本次响应返回）
     */
    @PostMapping("/admin/accounts/{id}/password/reset")
    @RequiresPermission("iam:credential:reset")
    @OperationLog(module = "iam", action = "password:admin-reset", targetType = "Account", targetSpEL = "#a0")
    public ApiResponse<String> reset(@PathVariable long id, @Valid @RequestBody PasswordResetRequest request) {
        return ApiResponse.success(credentials.adminReset(id, request.version()));
    }
}
