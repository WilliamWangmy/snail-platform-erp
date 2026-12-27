package com.snail.platform.iam.infrastructure.security;

import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.framework.web.operationlog.OperationLogPrincipalProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 操作日志主体提供者：经安全上下文门面取当前操作者，供框架切面留痕（详细设计 §4.3）。
 *
 * <p>framework-web 不可反向依赖 framework-security，故由本模块实现其 SPI。</p>
 */
@Component
public class IamOperationPrincipalProvider implements OperationLogPrincipalProvider {

    /** 只读安全上下文门面提供者；安全关闭时无 Bean，容忍缺失。 */
    private final ObjectProvider<SecurityContextFacade> securityContexts;

    /**
     * 创建主体提供者。
     *
     * @param securityContexts 安全上下文门面提供者
     */
    public IamOperationPrincipalProvider(ObjectProvider<SecurityContextFacade> securityContexts) {
        this.securityContexts = securityContexts;
    }

    /**
     * 取当前操作者账号 ID。
     *
     * @return 账号 ID，未认证或安全关闭时为 null
     */
    @Override
    public Long currentAccountId() {
        return principal() == null ? null : principal().userId();
    }

    /**
     * 取当前操作者显示名。
     *
     * @return 显示名，未认证或安全关闭时为 null
     */
    @Override
    public String currentDisplayName() {
        return principal() == null ? null : principal().displayName();
    }

    /**
     * 取当前主体。
     *
     * @return 平台主体，可空
     */
    private PlatformPrincipal principal() {
        SecurityContextFacade facade = securityContexts.getIfAvailable();
        return facade == null ? null : facade.currentPrincipal().orElse(null);
    }
}
