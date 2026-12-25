package com.snail.platform.hrm.config;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.error.CommonErrorCode;
import com.snail.platform.framework.data.tenant.TenantProvider;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 可信租户上下文入口：只读取框架 TenantProvider/安全门面，不接受请求体租户字段。
 */
@Component
public class HrmTenantContext {

    /** 数据层可信租户提供者。 */
    private final ObjectProvider<TenantProvider> tenantProviders;
    /** 安全域只读上下文门面。 */
    private final ObjectProvider<SecurityContextFacade> securityFacades;

    /**
     * 创建租户上下文读取器。
     *
     * @param tenantProviders 数据层可信租户提供者
     * @param securityFacades 安全域只读上下文门面
     */
    public HrmTenantContext(ObjectProvider<TenantProvider> tenantProviders,
                            ObjectProvider<SecurityContextFacade> securityFacades) {
        this.tenantProviders = tenantProviders;
        this.securityFacades = securityFacades;
    }

    /**
     * 获取当前已认证租户 ID；缺失时失败关闭。
     *
     * @return 正整数租户 ID
     */
    public long requireTenantId() {
        TenantProvider provider = tenantProviders.getIfAvailable();
        Long tenantId = provider == null ? null : provider.currentTenantId();
        if (tenantId == null) {
            SecurityContextFacade facade = securityFacades.getIfAvailable();
            if (facade != null) {
                tenantId = facade.currentTenantId().orElse(null);
            }
        }
        if (tenantId == null || tenantId <= 0) {
            throw new BizException(CommonErrorCode.UNAUTHORIZED);
        }
        return tenantId;
    }
}
