package com.snail.platform.framework.event.integration;

import com.snail.platform.framework.event.EventEnvelope;
import com.snail.platform.framework.event.EventScope;
import com.snail.platform.framework.event.context.EventTenantContext;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.task.IdentityScope;
import com.snail.platform.framework.security.task.SystemIdentityManager;
import java.util.Objects;
import java.util.Optional;

/**
 * framework-security 可选适配：发布读取可信租户，消费显式绑定系统主体。
 */
public final class SecurityEventTenantContext implements EventTenantContext {

    /** 只读安全上下文。 */
    private final SecurityContextFacade facade;
    /** 显式系统主体管理器。 */
    private final SystemIdentityManager identities;

    /**
     * 创建安全适配。
     *
     * @param facade 只读上下文
     * @param identities 系统主体管理器
     */
    public SecurityEventTenantContext(SecurityContextFacade facade, SystemIdentityManager identities) {
        this.facade = Objects.requireNonNull(facade, "facade");
        this.identities = Objects.requireNonNull(identities, "identities");
    }

    @Override
    public Optional<Long> currentTenantId() {
        return facade.currentTenantId();
    }

    @Override
    public Scope openConsumerScope(EventEnvelope<?> event) {
        Objects.requireNonNull(event, "event");
        IdentityScope identity = event.scope() == EventScope.TENANT
                ? identities.openForTenant(Objects.requireNonNull(event.tenantId(), "tenantId"))
                : identities.openGlobal();
        return identity::close;
    }
}
