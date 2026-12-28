package com.snail.platform.iam.infrastructure.web.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.config.IamTenantContext;
import com.snail.platform.iam.infrastructure.convert.AuditConverter;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.audit.AuditLogMapper;
import com.snail.platform.iam.infrastructure.persistence.po.audit.AuditLogPo;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/**
 * 审计查询范围与谓词约束测试。
 */
class AuditControllerTest {

    private AuditLogMapper auditLogMapper;
    private IamTenantContext tenantContext;
    private AuditController controller;

    /**
     * 初始化审计日志 Lambda 列缓存。
     */
    @BeforeAll
    static void initLambdaCache() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, AuditLogPo.class);
    }

    /**
     * 构造控制器并让分页查询返回空页。
     */
    @BeforeEach
    void setUp() {
        IamPersistence persistence = mock(IamPersistence.class);
        auditLogMapper = mock(AuditLogMapper.class);
        tenantContext = mock(IamTenantContext.class);
        when(persistence.mapper(AuditLogMapper.class)).thenReturn(auditLogMapper);
        when(tenantContext.requireTenantId()).thenReturn(7L);
        when(auditLogMapper.selectPage(any(Page.class), any())).thenReturn(new Page<AuditLogPo>(1, 20, 0));
        controller = new AuditController(persistence, tenantContext, mock(AuditConverter.class));
    }

    /**
     * 平台级查询必须锁定 tenant_id 为空，不能借平台分支读取租户审计。
     */
    @Test
    void platformScopeFiltersNullTenant() {
        controller.list("LOGIN_POLICY_CHANGE", null, null, null, null, "platform", 1, 20);

        LambdaQueryWrapper<AuditLogPo> wrapper = captureWrapper();
        assertThat(wrapper.getSqlSegment()).contains("event_type", "tenant_id IS NULL");
        assertThat(wrapper.getParamNameValuePairs().values()).contains("LOGIN_POLICY_CHANGE");
        assertThat(wrapper.getParamNameValuePairs().values()).doesNotContain(7L);
        verify(tenantContext, never()).requireTenantId();
    }

    /**
     * 租户级查询显式绑定当前租户，且不会退化为平台查询。
     */
    @Test
    void tenantScopeFiltersCurrentTenant() {
        controller.list("LOGIN_SUCCESS", null, null, null, null, " TENANT ", 1, 20);

        LambdaQueryWrapper<AuditLogPo> wrapper = captureWrapper();
        assertThat(wrapper.getSqlSegment()).contains("tenant_id", "event_type");
        assertThat(wrapper.getSqlSegment()).doesNotContain("tenant_id IS NULL");
        assertThat(wrapper.getParamNameValuePairs().values()).contains(7L, "LOGIN_SUCCESS");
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
        verify(auditLogMapper, never()).selectPage(any(), any());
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
        verify(auditLogMapper, never()).selectPage(any(), any());
    }

    /**
     * 捕获控制器传给 Mapper 的查询包装器。
     *
     * @return 审计查询包装器
     */
    @SuppressWarnings("unchecked")
    private LambdaQueryWrapper<AuditLogPo> captureWrapper() {
        ArgumentCaptor<LambdaQueryWrapper<AuditLogPo>> captor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(auditLogMapper).selectPage(any(Page.class), captor.capture());
        return captor.getValue();
    }
}
