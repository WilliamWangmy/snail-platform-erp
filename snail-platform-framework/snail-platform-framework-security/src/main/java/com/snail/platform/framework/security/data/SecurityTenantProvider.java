package com.snail.platform.framework.security.data;

import com.snail.platform.framework.data.tenant.TenantProvider;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * framework-data 可信租户窄接口的安全实现。
 *
 * <p>优先返回数据层受控跨租户执行入口显式绑定的当前租户，否则返回当前已验证主体
 * 绑定的正整数 tenant_id 或显式身份作用域绑定的当前租户；不读取请求头、请求参数、
 * MDC 或任意线程局部变量作为补充来源。缺失时由数据层拒绝受保护表的访问。</p>
 */
public final class SecurityTenantProvider implements TenantProvider {

    /** 只读安全上下文门面。 */
    private final SecurityContextFacade securityContextFacade;

    /** 数据层受控跨租户执行入口当前绑定的目标租户读取器；未注入时为 null。 */
    private final Supplier<Long> controlledTenantSupplier;

    /**
     * 创建租户提供者。
     *
     * @param securityContextFacade 安全上下文门面
     */
    public SecurityTenantProvider(SecurityContextFacade securityContextFacade) {
        this(securityContextFacade, null);
    }

    /**
     * 创建带受控跨租户租户绑定读取能力的租户提供者。
     *
     * @param securityContextFacade 安全上下文门面
     * @param controlledTenantSupplier 数据层受控执行入口当前绑定租户的读取器，可为 null
     */
    public SecurityTenantProvider(SecurityContextFacade securityContextFacade,
                                  Supplier<Long> controlledTenantSupplier) {
        this.securityContextFacade = Objects.requireNonNull(securityContextFacade, "securityContextFacade");
        this.controlledTenantSupplier = controlledTenantSupplier;
    }

    @Override
    public Long currentTenantId() {
        if (controlledTenantSupplier != null) {
            Long controlledTenantId = controlledTenantSupplier.get();
            if (controlledTenantId != null && controlledTenantId > 0) {
                // 数据层受控跨租户执行绑定期间，优先返回该目标租户
                return controlledTenantId;
            }
        }
        return securityContextFacade.currentTenantId().orElse(null);
    }
}
