package com.snail.erp.common.config;

import com.snail.platform.framework.core.clock.SnailClock;
import com.snail.platform.framework.core.clock.SystemSnailClock;
import com.snail.platform.framework.core.error.CommonErrorCode;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.framework.security.principal.PrincipalType;
import com.snail.platform.framework.data.tenant.TenantProvider;
import java.time.Instant;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * common 读取可信租户、操作者与统一时钟的上下文入口；不信任请求参数中的租户或操作者。
 */
@Component
public class CommonContext {

    /** 受信任租户提供者，可为空。 */
    private final ObjectProvider<TenantProvider> tenantProvider;
    /** 安全上下文门面。 */
    private final SecurityContextFacade securityContext;
    /** 统一时钟。 */
    private final SnailClock clock;

    /**
     * 创建上下文。
     *
     * @param tenantProvider 租户提供者
     * @param securityContext 安全上下文门面
     * @param clockProvider 时钟提供者
     */
    public CommonContext(ObjectProvider<TenantProvider> tenantProvider,
                         SecurityContextFacade securityContext,
                         ObjectProvider<SnailClock> clockProvider) {
        this.tenantProvider = tenantProvider;
        this.securityContext = securityContext;
        SnailClock available = clockProvider.getIfAvailable();
        this.clock = available == null ? SystemSnailClock.INSTANCE : available;
    }

    /**
     * 读取当前可信租户，缺失或非法时拒绝。
     *
     * @return 租户 ID
     */
    public long requireTenantId() {
        TenantProvider provider = tenantProvider.getIfAvailable();
        Long tenantId = provider == null ? null : provider.currentTenantId();
        if (tenantId == null) {
            tenantId = securityContext.currentTenantId().orElse(null);
        }
        if (tenantId == null || tenantId <= 0) {
            throw new BizException(CommonErrorCode.UNAUTHORIZED);
        }
        return tenantId;
    }

    /**
     * 当前登录主体，未登录时为空。
     *
     * @return 安全上下文主体
     */
    public Optional<PlatformPrincipal> currentPrincipal() {
        return securityContext.currentPrincipal();
    }

    /**
     * 当前操作者 ID；系统主体或无主体线程统一返回 0，保证调度写入使用 SYSTEM 审计身份。
     *
     * @return 操作者 ID
     */
    public long actorId() {
        return currentPrincipal()
                .filter(principal -> principal.principalType() != PrincipalType.SYSTEM)
                .map(PlatformPrincipal::userId)
                .orElse(0L);
    }

    /**
     * 当前操作者显示名；系统主体或无主体时统一使用 SYSTEM。
     *
     * @return 显示名快照
     */
    public String actorName() {
        if (currentPrincipal().map(PlatformPrincipal::principalType)
                .filter(PrincipalType.SYSTEM::equals).isPresent()) {
            return "SYSTEM";
        }
        return currentPrincipal().map(PlatformPrincipal::displayName)
                .filter(name -> name != null && !name.isBlank()).orElse("system");
    }

    /**
     * 统一当前 UTC 时刻。
     *
     * @return 当前时间
     */
    public Instant now() {
        return clock.now();
    }
}
