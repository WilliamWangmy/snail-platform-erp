package com.snail.erp.approval.application;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import com.snail.platform.framework.data.datasource.ModuleDataAccess;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** 审批模块数据访问与安全上下文入口。 */
@Component
public class ApprovalJdbc {

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final SecurityContextFacade securityContext;

    public ApprovalJdbc(ModuleDataSourceRegistry moduleDataSourceRegistry, SecurityContextFacade securityContext) {
        ModuleDataAccess access = moduleDataSourceRegistry.require(ApprovalModule.MODULE_ID);
        this.jdbcTemplate = access.jdbcTemplate();
        this.transactionTemplate = new TransactionTemplate(access.transactionManager());
        this.securityContext = securityContext;
    }

    JdbcTemplate jdbc() {
        return jdbcTemplate;
    }

    <T> T inTx(Supplier<T> action) {
        return transactionTemplate.execute(status -> action.get());
    }

    void inTx(Runnable action) {
        transactionTemplate.executeWithoutResult(status -> action.run());
    }

    Long tenantId() {
        Optional<Long> tenantId = securityContext.currentTenantId();
        if (tenantId.isEmpty()) {
            throw BizException.unauthorized("approval.error.tenant_missing");
        }
        return tenantId.get();
    }

    String userId() {
        return securityContext.currentPrincipal()
                .map(principal -> principal.userId())
                .map(String::valueOf)
                .orElseThrow(() -> BizException.unauthorized("approval.error.user_missing"));
    }

    String userName() {
        return securityContext.currentPrincipal()
                .map(principal -> principal.displayName() == null
                        ? String.valueOf(principal.userId()) : principal.displayName())
                .orElse(userId());
    }

    Long numericUserId() {
        try {
            return Long.valueOf(userId());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    void requirePermission(String permission) {
        if (!securityContext.hasPermission(permission)) {
            throw BizException.forbidden("approval.error.permission_denied");
        }
    }

    boolean hasPermission(String permission) {
        return securityContext.hasPermission(permission);
    }
}
