package com.snail.platform.framework.security.data;

import com.snail.platform.framework.data.tenant.TenantProvider;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import java.util.Objects;

/**
 * framework-data 可信租户窄接口的安全实现。
 *
 * <p>只返回当前已验证主体绑定的正整数 tenant_id，或显式身份作用域
 * 已绑定的当前租户；不读取请求头、请求参数、MDC 或任意线程局部变量
 * 作为补充来源。缺失时由数据层拒绝受保护表的访问。</p>
 */
public final class SecurityTenantProvider implements TenantProvider {

    /** 只读安全上下文门面。 */
    private final SecurityContextFacade securityContextFacade;

    /**
     * 创建租户提供者。
     *
     * @param securityContextFacade 安全上下文门面
     */
    public SecurityTenantProvider(SecurityContextFacade securityContextFacade) {
        this.securityContextFacade = Objects.requireNonNull(securityContextFacade, "securityContextFacade");
    }

    @Override
    public Long currentTenantId() {
        return securityContextFacade.currentTenantId().orElse(null);
    }
}
