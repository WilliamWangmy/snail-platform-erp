package com.snail.platform.framework.security.data;

import com.snail.platform.framework.data.audit.AuditActor;
import com.snail.platform.framework.data.audit.AuditActorProvider;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.framework.security.principal.PrincipalType;
import java.util.Objects;

/**
 * framework-data 审计主体窄接口的安全实现。
 *
 * <p>从当前已认证的用户主体或受信任绑定的系统主体生成 AuditActor；
 * 用户主体的 id 必须等于令牌中的正整数 uid，displayName 必须来自
 * display_name 契约约束后的值。缺少可信主体或主体不合规时不得伪造
 * 审计操作者，返回缺失状态并使需要审计的写入失败。</p>
 */
public final class SecurityAuditActorProvider implements AuditActorProvider {

    /** 只读安全上下文门面。 */
    private final SecurityContextFacade securityContextFacade;

    /**
     * 创建审计主体提供者。
     *
     * @param securityContextFacade 安全上下文门面
     */
    public SecurityAuditActorProvider(SecurityContextFacade securityContextFacade) {
        this.securityContextFacade = Objects.requireNonNull(securityContextFacade, "securityContextFacade");
    }

    @Override
    public AuditActor currentActor() {
        PlatformPrincipal principal = securityContextFacade.currentPrincipal().orElse(null);
        if (principal == null || principal.principalType() == PrincipalType.CLIENT) {
            // client 主体没有用户身份，不得生成审计操作者
            return null;
        }
        try {
            // AuditActor 复核正整数 ID 与显示名约束；不合规即按缺失处理
            return new AuditActor(principal.userId(), principal.displayName());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
