package com.snail.platform.framework.security.data;

import com.snail.platform.framework.data.audit.AuditActor;
import com.snail.platform.framework.data.tenant.TenantAccessAuthorizer;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.framework.security.principal.PrincipalType;
import com.snail.platform.framework.security.task.SystemIdentityManager;
import java.util.Objects;

/**
 * framework-data 受控跨租户授权窄接口的安全实现。
 *
 * <p>受控跨租户访问默认拒绝：只有目标租户等于当前租户，或目标租户明确
 * 包含在当前可信主体经 IAM 签发的 authorized_tenant_ids 集合中时才可允许；
 * 操作者与当前主体不匹配、授权集合缺失或越权时均拒绝。角色名、接口参数、
 * 请求头、超级管理员标识不能绕过该判断。跨租户的实际绑定与恢复仍由
 * framework-data 的受控入口完成。</p>
 */
public final class SecurityTenantAccessAuthorizer implements TenantAccessAuthorizer {

    /** 只读安全上下文门面。 */
    private final SecurityContextFacade securityContextFacade;

    /** 系统主体管理器，用于校验系统任务的租户授权。 */
    private final SystemIdentityManager systemIdentityManager;

    /**
     * 创建跨租户授权器。
     *
     * @param securityContextFacade 安全上下文门面
     * @param systemIdentityManager 系统主体管理器
     */
    public SecurityTenantAccessAuthorizer(SecurityContextFacade securityContextFacade,
                                          SystemIdentityManager systemIdentityManager) {
        this.securityContextFacade = Objects.requireNonNull(securityContextFacade, "securityContextFacade");
        this.systemIdentityManager = Objects.requireNonNull(systemIdentityManager, "systemIdentityManager");
    }

    @Override
    public boolean canAccess(AuditActor actor, long tenantId) {
        if (actor == null || tenantId <= 0) {
            return false;
        }
        PlatformPrincipal principal = securityContextFacade.currentPrincipal().orElse(null);
        if (principal == null) {
            // 缺少可信主体一律拒绝
            return false;
        }
        return switch (principal.principalType()) {
            // 用户主体：操作者必须就是当前主体，且目标租户在授权范围内
            case USER -> isActor(principal, actor) && userAccessAllowed(principal, tenantId);
            // 系统主体：仅允许其配置的可信租户集合或全局范围
            case SYSTEM -> isActor(principal, actor) && systemIdentityManager.canOperateTenant(principal, tenantId);
            // client 主体不得跨租户访问数据
            case CLIENT -> false;
        };
    }

    private boolean isActor(PlatformPrincipal principal, AuditActor actor) {
        // 授权集合与操作者必须与当前主体一致，防止复用其他操作者身份
        return principal.userId() != null && actor.id() == principal.userId();
    }

    private boolean userAccessAllowed(PlatformPrincipal principal, long tenantId) {
        if (tenantId == principal.tenantId()) {
            // 目标租户等于当前租户
            return true;
        }
        // 仅接受 IAM 签发并属于当前主体的受控授权集合
        return principal.authorizedTenantIds().contains(tenantId);
    }
}
