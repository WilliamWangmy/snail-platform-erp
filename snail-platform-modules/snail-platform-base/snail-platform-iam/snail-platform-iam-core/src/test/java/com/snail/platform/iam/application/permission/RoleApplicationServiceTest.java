package com.snail.platform.iam.application.permission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.iam.application.audit.IamAuditWriter;
import com.snail.platform.iam.config.IamProperties;
import com.snail.platform.iam.config.IamTenantContext;
import com.snail.platform.iam.config.IamTransactions;
import com.snail.platform.iam.infrastructure.convert.RoleConverter;
import com.snail.platform.iam.infrastructure.auth.AccountTokenRevocationStore;
import com.snail.platform.iam.infrastructure.event.IamEventPublisher;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.role.RoleMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.role.RolePermissionMapper;
import com.snail.platform.iam.infrastructure.persistence.po.role.RolePermissionPo;
import com.snail.platform.iam.infrastructure.persistence.po.role.RolePo;
import com.snail.platform.iam.infrastructure.web.permission.RoleController;
import java.lang.reflect.Method;
import java.util.List;
import java.util.function.Supplier;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

/**
 * 角色权限查询服务与接口权限声明测试。
 */
class RoleApplicationServiceTest {

    private IamPersistence persistence;
    private RoleMapper roleMapper;
    private RolePermissionMapper rolePermissionMapper;
    private IamTenantContext tenantContext;
    private RoleApplicationService service;

    /**
     * 初始化 MyBatis-Plus Lambda 列缓存，供查询条件构造。
     */
    @BeforeAll
    static void initLambdaCache() {
        MybatisConfiguration configuration = new MybatisConfiguration();
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(configuration, "");
        TableInfoHelper.initTableInfo(assistant, RolePo.class);
        TableInfoHelper.initTableInfo(assistant, RolePermissionPo.class);
    }

    /**
     * 构造被测服务，事务模板直接执行回调。
     */
    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        persistence = mock(IamPersistence.class);
        roleMapper = mock(RoleMapper.class);
        rolePermissionMapper = mock(RolePermissionMapper.class);
        tenantContext = mock(IamTenantContext.class);
        IamTransactions transactions = mock(IamTransactions.class);

        when(persistence.mapper(RoleMapper.class)).thenReturn(roleMapper);
        when(persistence.mapper(RolePermissionMapper.class)).thenReturn(rolePermissionMapper);
        when(tenantContext.requireTenantId()).thenReturn(7L);
        when(transactions.read(any())).thenAnswer(
                invocation -> ((Supplier<?>) invocation.getArgument(0)).get());

        service = new RoleApplicationService(
                persistence,
                mock(IamPermissionAssembler.class),
                transactions,
                tenantContext,
                mock(IamEventPublisher.class),
                mock(IamProperties.class),
                mock(RoleConverter.class),
                mock(IamAuditWriter.class),
                mock(ObjectProvider.class),
                mock(AccountTokenRevocationStore.class));
    }

    /**
     * 验证只返回当前租户、当前角色的权限码，并去重排序。
     */
    @Test
    void returnsSortedDistinctPermissionCodesForRoleInCurrentTenant() {
        RolePo role = new RolePo();
        role.setId(42L);
        role.setTenantId(7L);
        when(roleMapper.selectOne(any())).thenReturn(role);
        when(rolePermissionMapper.selectList(any())).thenReturn(List.of(
                permission("iam:role:view"),
                permission("iam:grant:view"),
                permission("iam:role:view")));

        assertThat(service.getPermissions(42L)).containsExactly("iam:grant:view", "iam:role:view");

        ArgumentCaptor<LambdaQueryWrapper<RolePermissionPo>> wrapperCaptor =
                ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(rolePermissionMapper).selectList(wrapperCaptor.capture());
        LambdaQueryWrapper<RolePermissionPo> wrapper = wrapperCaptor.getValue();
        assertThat(wrapper.getSqlSegment()).contains("tenant_id", "role_id", "permission_code");
        assertThat(wrapper.getParamNameValuePairs())
                .containsEntry("MPGENVAL1", 7L)
                .containsEntry("MPGENVAL2", 42L);
    }

    /**
     * 验证角色不存在或跨租户时拒绝查询且不读取授权表。
     */
    @Test
    void rejectsMissingRoleWithoutReadingPermissions() {
        when(roleMapper.selectOne(any())).thenReturn(null);

        assertThatThrownBy(() -> service.getPermissions(99L)).isInstanceOf(BizException.class);
        verify(rolePermissionMapper, never()).selectList(any());
    }

    /**
     * 验证角色权限查询端点声明的权限码与设计一致。
     *
     * @throws NoSuchMethodException 方法不存在时失败
     */
    @Test
    void getPermissionsEndpointRequiresGrantViewPermission() throws NoSuchMethodException {
        Method method = RoleController.class.getMethod("getPermissions", long.class);
        assertThat(method.getAnnotation(RequiresPermission.class).value()).containsExactly("iam:grant:view");
    }

    private static RolePermissionPo permission(String code) {
        RolePermissionPo po = new RolePermissionPo();
        po.setTenantId(7L);
        po.setRoleId(42L);
        po.setPermissionCode(code);
        return po;
    }
}
