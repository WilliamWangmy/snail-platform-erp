package com.snail.platform.iam.application.permission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.iam.application.audit.IamAuditWriter;
import com.snail.platform.iam.config.IamProperties;
import com.snail.platform.iam.config.IamTenantContext;
import com.snail.platform.iam.config.IamTransactions;
import com.snail.platform.iam.domain.model.RoleData;
import com.snail.platform.iam.domain.repository.AccountRepository;
import com.snail.platform.iam.domain.repository.AccountRoleRepository;
import com.snail.platform.iam.domain.repository.RolePermissionRepository;
import com.snail.platform.iam.domain.repository.RoleRepository;
import com.snail.platform.iam.infrastructure.auth.AccountTokenRevocationStore;
import com.snail.platform.iam.infrastructure.event.IamEventPublisher;
import com.snail.platform.iam.infrastructure.web.permission.RoleController;
import java.lang.reflect.Method;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * 角色权限查询服务与接口权限声明测试。
 */
class RoleApplicationServiceTest {

    private RoleRepository roleRepository;
    private RolePermissionRepository rolePermissionRepository;
    private IamTenantContext tenantContext;
    private RoleApplicationService service;

    /**
     * 构造被测服务（仓库以 mock 替代），事务模板直接执行回调。
     */
    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        roleRepository = mock(RoleRepository.class);
        rolePermissionRepository = mock(RolePermissionRepository.class);
        tenantContext = mock(IamTenantContext.class);
        IamTransactions transactions = mock(IamTransactions.class);

        when(tenantContext.requireTenantId()).thenReturn(7L);
        when(transactions.read(any())).thenAnswer(
                invocation -> ((Supplier<?>) invocation.getArgument(0)).get());

        service = new RoleApplicationService(
                roleRepository,
                rolePermissionRepository,
                mock(AccountRoleRepository.class),
                mock(AccountRepository.class),
                mock(IamPermissionAssembler.class),
                transactions,
                tenantContext,
                mock(IamEventPublisher.class),
                mock(IamProperties.class),
                mock(IamAuditWriter.class),
                mock(ObjectProvider.class),
                mock(AccountTokenRevocationStore.class));
    }

    /**
     * 验证按当前租户、当前角色向仓库读取权限码并原样返回。
     */
    @Test
    void returnsPermissionCodesForRoleInCurrentTenant() {
        RoleData role = new RoleData();
        role.setId(42L);
        role.setTenantId(7L);
        when(roleRepository.findInTenant(7L, 42L)).thenReturn(role);
        when(rolePermissionRepository.findCodes(7L, 42L))
                .thenReturn(List.of("iam:grant:view", "iam:role:view"));

        assertThat(service.getPermissions(42L)).containsExactly("iam:grant:view", "iam:role:view");
        verify(roleRepository).findInTenant(7L, 42L);
        verify(rolePermissionRepository).findCodes(7L, 42L);
    }

    /**
     * 验证角色不存在或跨租户时拒绝查询且不读取授权表。
     */
    @Test
    void rejectsMissingRoleWithoutReadingPermissions() {
        when(roleRepository.findInTenant(7L, 99L)).thenReturn(null);

        assertThatThrownBy(() -> service.getPermissions(99L)).isInstanceOf(BizException.class);
        verify(rolePermissionRepository, never()).findCodes(any(Long.class), any(Long.class));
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
}
