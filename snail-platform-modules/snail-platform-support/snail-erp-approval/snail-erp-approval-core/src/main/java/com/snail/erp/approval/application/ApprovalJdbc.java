package com.snail.erp.approval.application;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import com.snail.platform.framework.data.datasource.ModuleDataAccess;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import java.util.Optional;
import java.util.function.Supplier;
import org.flowable.common.engine.impl.javax.el.ELException;
import org.flowable.common.engine.api.FlowableException;
import org.flowable.common.engine.api.FlowableObjectNotFoundException;
import org.flowable.common.engine.api.FlowableOptimisticLockingException;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** 审批模块事务与安全上下文入口（数据访问由 MyBatis-Plus 仓储承担）。 */
@Component
public class ApprovalJdbc {

    private final TransactionTemplate transactionTemplate;
    private final SecurityContextFacade securityContext;

    public ApprovalJdbc(ModuleDataSourceRegistry moduleDataSourceRegistry, SecurityContextFacade securityContext) {
        ModuleDataAccess access = moduleDataSourceRegistry.require(ApprovalModule.MODULE_ID);
        this.transactionTemplate = new TransactionTemplate(access.transactionManager());
        this.securityContext = securityContext;
    }

    <T> T inTx(Supplier<T> action) {
        try {
            return transactionTemplate.execute(status -> action.get());
        } catch (RuntimeException ex) {
            throw translate(ex);
        }
    }

    void inTx(Runnable action) {
        try {
            transactionTemplate.executeWithoutResult(status -> action.run());
        } catch (RuntimeException ex) {
            throw translate(ex);
        }
    }

    /** 将引擎乐观锁与并发唯一键冲突转为受控 409，将表达式求值异常转为受控 400，避免 500 泄漏。 */
    private RuntimeException translate(RuntimeException ex) {
        if (ex instanceof BizException) {
            return ex;
        }
        if (ex instanceof FlowableOptimisticLockingException
                || ex instanceof OptimisticLockingFailureException
                || ex instanceof CannotAcquireLockException
                || ex instanceof DuplicateKeyException) {
            return BizException.conflict("approval.error.concurrent_conflict");
        }
        if (ex instanceof FlowableObjectNotFoundException) {
            return BizException.notFound("approval.error.task_not_found");
        }
        if (ex instanceof ELException) {
            return BizException.badRequest("approval.error.expression_evaluation");
        }
        if (ex instanceof FlowableException) {
            String message = ex.getMessage() == null ? "" : ex.getMessage();
            if (message.contains("Unknown property") || message.contains("Cannot resolve")
                    || message.contains("could not resolve") || message.contains("Cannot compare")
                    || message.contains("Cannot coerce") || message.contains("Error reading")
                    || message.contains("ELException") || message.contains("PropertyNotFoundException")
                    || message.contains("Unknown variable") || causedByExpressionFailure(ex)) {
                return BizException.badRequest("approval.error.expression_evaluation");
            }
        }
        return ex;
    }

    private boolean causedByExpressionFailure(Throwable error) {
        Throwable current = error == null ? null : error.getCause();
        int depth = 0;
        while (current != null && depth++ < 10) {
            if (current instanceof ELException || current instanceof NumberFormatException) {
                return true;
            }
            current = current.getCause();
        }
        return false;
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
