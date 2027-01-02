package com.snail.platform.iam.application.datapermission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.iam.api.dto.datarule.DataRuleSaveRequest;
import com.snail.platform.iam.api.enums.DataScopeType;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.application.audit.IamAuditWriter;
import com.snail.platform.iam.config.IamTenantContext;
import com.snail.platform.iam.config.IamTransactions;
import com.snail.platform.iam.domain.DataScopeResolver;
import com.snail.platform.iam.domain.model.DataPermissionRuleData;
import com.snail.platform.iam.domain.repository.DataPermissionRuleRepository;
import com.snail.platform.iam.infrastructure.event.IamEventPublisher;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * 数据权限规则更新服务测试：缺版本 400、版本冲突 409、成功更新保留缺省优先级。
 */
class DataPermissionRuleApplicationServiceTest {

    private DataPermissionRuleRepository ruleRepository;
    private IamEventPublisher events;
    private DataPermissionRuleApplicationService service;

    /**
     * 构造被测服务（仓库与事件发布以 mock 替代），事务模板直接执行回调。
     */
    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        ruleRepository = mock(DataPermissionRuleRepository.class);
        events = mock(IamEventPublisher.class);
        IamTenantContext tenantContext = mock(IamTenantContext.class);
        IamTransactions transactions = mock(IamTransactions.class);
        when(tenantContext.requireTenantId()).thenReturn(7L);
        when(transactions.execute(any())).thenAnswer(
                invocation -> ((Supplier<?>) invocation.getArgument(0)).get());
        service = new DataPermissionRuleApplicationService(
                ruleRepository,
                mock(DataScopeResolver.class),
                transactions,
                tenantContext,
                events,
                mock(IamAuditWriter.class));
    }

    /**
     * 验证 PATCH 未携带 version 时返回 400 请求非法，不做更新也不发事件。
     */
    @Test
    void rejectsUpdateWithoutVersionAsBadRequest() {
        DataRuleSaveRequest request = new DataRuleSaveRequest(
                null, "ACCOUNT", 2L, "hrm", "EMPLOYEE", DataScopeType.ORGANIZATIONS, List.of(6L), null);

        assertThatThrownBy(() -> service.update(1L, request))
                .isInstanceOf(BizException.class)
                .satisfies(ex -> assertThat(((BizException) ex).getErrorCode()).isEqualTo(IamErrorCode.REQUEST_INVALID));
        verify(ruleRepository, never()).updateOptimistic(any(), anyInt());
        verify(events, never()).publish(anyString(), anyLong(), any(), any());
    }

    /**
     * 验证携带过期 version 时返回 409 版本冲突且不发布规则变更事件。
     */
    @Test
    void rejectsStaleVersionWithConflict() {
        when(ruleRepository.findInTenant(7L, 1L)).thenReturn(rule(50));
        when(ruleRepository.updateOptimistic(any(), anyInt())).thenReturn(false);
        DataRuleSaveRequest request = new DataRuleSaveRequest(
                9, "ACCOUNT", 2L, "hrm", "EMPLOYEE", DataScopeType.ORGANIZATIONS, List.of(6L), null);

        assertThatThrownBy(() -> service.update(1L, request))
                .isInstanceOf(BizException.class)
                .satisfies(ex -> assertThat(((BizException) ex).getErrorCode()).isEqualTo(IamErrorCode.VERSION_CONFLICT));
        verify(ruleRepository).updateOptimistic(any(), org.mockito.ArgumentMatchers.eq(9));
        verify(events, never()).publish(anyString(), anyLong(), any(), any());
    }

    /**
     * 验证成功更新时写回请求字段、保留缺省优先级并发布规则变更事件。
     */
    @Test
    void updatesRuleKeepingPriorityWhenOmitted() {
        when(ruleRepository.findInTenant(7L, 1L)).thenReturn(rule(50));
        when(ruleRepository.updateOptimistic(any(), anyInt())).thenReturn(true);
        DataRuleSaveRequest request = new DataRuleSaveRequest(
                3, "ACCOUNT", 2L, " hrm ", "EMPLOYEE", DataScopeType.ORGANIZATIONS, List.of(6L), null);

        service.update(1L, request);

        ArgumentCaptor<DataPermissionRuleData> captor = ArgumentCaptor.forClass(DataPermissionRuleData.class);
        verify(ruleRepository).updateOptimistic(captor.capture(), org.mockito.ArgumentMatchers.eq(3));
        DataPermissionRuleData saved = captor.getValue();
        assertThat(saved.getPriority()).isEqualTo(50);
        assertThat(saved.getVersion()).isEqualTo(3);
        assertThat(saved.getDomain()).isEqualTo("hrm");
        assertThat(saved.getScopeType()).isEqualTo("ORGANIZATIONS");
        assertThat(saved.getScopeIdsAsList()).containsExactly(6L);
        verify(events).publish(anyString(), org.mockito.ArgumentMatchers.eq(7L),
                org.mockito.ArgumentMatchers.eq(1L), any());
    }

    private static DataPermissionRuleData rule(int priority) {
        DataPermissionRuleData data = new DataPermissionRuleData();
        data.setId(1L);
        data.setTenantId(7L);
        data.setPrincipalType("ACCOUNT");
        data.setPrincipalId(2L);
        data.setDomain("hrm");
        data.setResourceType("EMPLOYEE");
        data.setScopeType("DEPARTMENT_WITH_CHILDREN");
        data.setScopeIds("[4]");
        data.setPriority(priority);
        data.setStatus("ENABLED");
        data.setVersion(3);
        return data;
    }
}
