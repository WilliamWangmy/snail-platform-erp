package com.snail.platform.iam.infrastructure.web.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.config.IamTenantContext;
import com.snail.platform.iam.domain.model.AuditLogQuery;
import com.snail.platform.iam.domain.repository.AuditLogRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * 审计查询范围与谓词约束测试。
 */
class AuditControllerTest {

    private AuditLogRepository auditLogRepository;
    private IamTenantContext tenantContext;
    private AuditController controller;

    /**
     * 构造控制器并让分页查询返回空页。
     */
    @BeforeEach
    void setUp() {
        auditLogRepository = mock(AuditLogRepository.class);
        tenantContext = mock(IamTenantContext.class);
        when(tenantContext.requireTenantId()).thenReturn(7L);
        when(auditLogRepository.page(any())).thenReturn(PageResult.of(List.of(), 0L, 1, 20));
        controller = new AuditController(auditLogRepository, tenantContext);
    }

    /**
     * 平台级查询必须锁定 tenant_id 为空，不能借平台分支读取租户审计。
     */
    @Test
    void platformScopeFiltersNullTenant() {
        controller.list("LOGIN_POLICY_CHANGE", null, null, null, null, "platform", 1, 20);

        AuditLogQuery query = captureQuery();
        assertThat(query.platformScope()).isTrue();
        assertThat(query.tenantId()).isNull();
        assertThat(query.eventType()).isEqualTo("LOGIN_POLICY_CHANGE");
        verify(tenantContext, never()).requireTenantId();
    }

    /**
     * 租户级查询显式绑定当前租户，且不会退化为平台查询。
     */
    @Test
    void tenantScopeFiltersCurrentTenant() {
        controller.list("LOGIN_SUCCESS", null, null, null, null, " TENANT ", 1, 20);

        AuditLogQuery query = captureQuery();
        assertThat(query.platformScope()).isFalse();
        assertThat(query.tenantId()).isEqualTo(7L);
        assertThat(query.eventType()).isEqualTo("LOGIN_SUCCESS");
    }

    /**
     * 未知 scope 直接拒绝，避免被当作租户或平台范围执行。
     */
    @Test
    void invalidScopeIsRejected() {
        BizException error = catchThrowableOfType(
                () -> controller.list("LOGIN_SUCCESS", null, null, null, null, "all", 1, 20),
                BizException.class);

        assertThat(error.getErrorCode()).isEqualTo(IamErrorCode.REQUEST_INVALID);
        verify(auditLogRepository, never()).page(any());
    }

    /**
     * 平台级查询缺少事件类型时拒绝，不允许无谓词导出。
     */
    @Test
    void platformScopeRequiresEventType() {
        BizException error = catchThrowableOfType(
                () -> controller.list(" ", null, null, null, null, "platform", 1, 20),
                BizException.class);

        assertThat(error.getErrorCode()).isEqualTo(IamErrorCode.REQUEST_INVALID);
        verify(auditLogRepository, never()).page(any());
    }

    /**
     * 捕获控制器传给仓库的查询条件。
     *
     * @return 审计查询条件
     */
    private AuditLogQuery captureQuery() {
        ArgumentCaptor<AuditLogQuery> captor = ArgumentCaptor.forClass(AuditLogQuery.class);
        verify(auditLogRepository).page(captor.capture());
        return captor.getValue();
    }
}
