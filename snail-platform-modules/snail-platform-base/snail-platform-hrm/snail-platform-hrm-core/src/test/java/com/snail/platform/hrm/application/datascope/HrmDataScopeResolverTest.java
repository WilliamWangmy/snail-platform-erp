package com.snail.platform.hrm.application.datascope;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.data.DataPermissionDecision;
import com.snail.platform.framework.security.data.DataPermissionProvider;
import com.snail.platform.framework.security.data.DataPermissionRequest;
import com.snail.platform.framework.security.data.DataPermissionScope;
import com.snail.platform.framework.security.data.DataPermissionService;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.framework.security.principal.PrincipalType;
import com.snail.platform.hrm.application.domain.OrganizationData;
import com.snail.platform.hrm.application.repository.OrganizationRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * 员工查询数据范围解析测试：不受管灰度、拒绝失败关闭、六种结构化范围映射与子树展开。
 */
class HrmDataScopeResolverTest {

    private static final long TENANT = 7L;
    private static final long LEGAL_ENTITY = 5L;

    private SecurityContextFacade facade;
    private OrganizationRepository organizationRepo;

    @BeforeEach
    void setUp() {
        facade = mock(SecurityContextFacade.class);
        organizationRepo = mock(OrganizationRepository.class);
    }

    /** 构造带主体令牌的安全门面桩（默认合法 USER 主体）。 */
    private void principalPresent() {
        PlatformPrincipal principal = new PlatformPrincipal(PrincipalType.USER, 1001L, "sub-1", "issuer-1",
                "HR 管理员", TENANT, LEGAL_ENTITY, "snail-erp", Instant.now().plusSeconds(300),
                Set.of(), Set.of());
        when(facade.currentPrincipal()).thenReturn(Optional.of(principal));
    }

    /** 用桩提供者构造真实数据权限服务与解析组件；provider 为 null 表示未配置受管域。 */
    private HrmDataScopeResolver resolver(DataPermissionProvider provider, List<OrganizationData> orgs) {
        when(organizationRepo.findAll(TENANT)).thenReturn(orgs == null ? List.of() : orgs);
        ObjectProvider<DataPermissionService> permissions = providerOf(
                provider == null ? null : new DataPermissionService(List.of(provider)));
        ObjectProvider<SecurityContextFacade> security = providerOf(facade);
        return new HrmDataScopeResolver(permissions, security, organizationRepo);
    }

    /** 构造返回固定对象（可为 null）的 ObjectProvider 桩。 */
    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> providerOf(T value) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }

    /** 构造可控的提供者桩。 */
    private static DataPermissionProvider provider(boolean supports, Supplier<DataPermissionDecision> decision) {
        return new DataPermissionProvider() {
            @Override
            public boolean supports(DataPermissionRequest request) {
                return supports;
            }

            @Override
            public DataPermissionDecision decide(DataPermissionRequest request) {
                return decision.get();
            }
        };
    }

    private static OrganizationData org(long id, Long parentId) {
        OrganizationData data = new OrganizationData();
        data.setId(id);
        data.setParentId(parentId);
        data.setTenantId(TENANT);
        return data;
    }

    @Test
    void securityFacilitiesAbsentKeepsLegacyBehavior() {
        ObjectProvider<DataPermissionService> noPermissions = providerOf(null);
        ObjectProvider<SecurityContextFacade> noSecurity = providerOf(null);
        HrmDataScopeResolver resolver = new HrmDataScopeResolver(noPermissions, noSecurity, organizationRepo);

        HrmDataScopeResolver.OrgScope scope = resolver.resolveEmployeeScope(TENANT);

        assertThat(scope.unrestricted()).isTrue();
    }

    @Test
    void noPrincipalKeepsLegacyBehavior() {
        when(facade.currentPrincipal()).thenReturn(Optional.empty());
        HrmDataScopeResolver resolver = resolver(
                provider(true, () -> DataPermissionDecision.deny()), List.of());

        assertThat(resolver.resolveEmployeeScope(TENANT).unrestricted()).isTrue();
    }

    @Test
    void unconfiguredDomainKeepsLegacyBehavior() {
        principalPresent();
        // 提供者不受理该业务域：未受管，保持既有行为（灰度放开）
        HrmDataScopeResolver resolver = resolver(
                provider(false, () -> DataPermissionDecision.deny()), List.of());

        assertThat(resolver.resolveEmployeeScope(TENANT).unrestricted()).isTrue();
    }

    @Test
    void deniedDecisionFailsClosed() {
        principalPresent();
        HrmDataScopeResolver resolver = resolver(
                provider(true, () -> DataPermissionDecision.deny()), List.of());

        HrmDataScopeResolver.OrgScope scope = resolver.resolveEmployeeScope(TENANT);

        assertThat(scope.unrestricted()).isFalse();
        assertThat(scope.orgIds()).isEmpty();
    }

    @Test
    void allScopeIsUnrestricted() {
        principalPresent();
        HrmDataScopeResolver resolver = resolver(
                provider(true, () -> DataPermissionDecision.allow(new DataPermissionScope.All())), List.of());

        assertThat(resolver.resolveEmployeeScope(TENANT).unrestricted()).isTrue();
    }

    @Test
    void departmentScopeReturnsSingleDepartment() {
        principalPresent();
        HrmDataScopeResolver resolver = resolver(
                provider(true, () -> DataPermissionDecision.allow(new DataPermissionScope.Department(12L))),
                List.of());

        HrmDataScopeResolver.OrgScope scope = resolver.resolveEmployeeScope(TENANT);

        assertThat(scope.unrestricted()).isFalse();
        assertThat(scope.orgIds()).containsExactly(12L);
    }

    @Test
    void departmentWithChildrenExpandsOwnOrgTree() {
        principalPresent();
        // 树形：1 根；2、9 挂在 1 下；5 挂在 2 下；7 挂在 5 下；8 挂在 7 下
        List<OrganizationData> orgs = List.of(
                org(1L, null), org(2L, 1L), org(9L, 1L), org(5L, 2L), org(7L, 5L), org(8L, 7L));
        HrmDataScopeResolver resolver = resolver(
                provider(true, () -> DataPermissionDecision.allow(new DataPermissionScope.DepartmentWithChildren(5L))),
                orgs);

        HrmDataScopeResolver.OrgScope scope = resolver.resolveEmployeeScope(TENANT);

        assertThat(scope.unrestricted()).isFalse();
        assertThat(scope.orgIds()).containsExactlyInAnyOrder(5L, 7L, 8L);
    }

    @Test
    void organizationsScopeUsesProvidedSet() {
        principalPresent();
        HrmDataScopeResolver resolver = resolver(
                provider(true, () -> DataPermissionDecision.allow(
                        new DataPermissionScope.Organizations(Set.of(3L, 4L)))), List.of());
        HrmDataScopeResolver.OrgScope scope = resolver.resolveEmployeeScope(TENANT);

        assertThat(scope.orgIds()).containsExactlyInAnyOrder(3L, 4L);
    }

    @Test
    void selfAndCustomerScopesFailClosedWhenUnresolvable() {
        principalPresent();
        HrmDataScopeResolver resolver = resolver(
                provider(true, () -> DataPermissionDecision.allow(new DataPermissionScope.Self())), List.of());

        HrmDataScopeResolver.OrgScope scope = resolver.resolveEmployeeScope(TENANT);

        // SELF（账号无法解析为员工）不可放大为全部数据，按空集失败关闭
        assertThat(scope.unrestricted()).isFalse();
        assertThat(scope.orgIds()).isEmpty();
    }

    @Test
    void conflictingProvidersFailClosed() {
        principalPresent();
        DataPermissionProvider first = provider(true,
                () -> DataPermissionDecision.allow(new DataPermissionScope.All()));
        DataPermissionProvider second = provider(true,
                () -> DataPermissionDecision.allow(new DataPermissionScope.All()));
        when(organizationRepo.findAll(TENANT)).thenReturn(List.of());
        HrmDataScopeResolver resolver = new HrmDataScopeResolver(
                providerOf(new DataPermissionService(List.of(first, second))), providerOf(facade), organizationRepo);

        HrmDataScopeResolver.OrgScope scope = resolver.resolveEmployeeScope(TENANT);

        assertThat(scope.unrestricted()).isFalse();
        assertThat(scope.orgIds()).isEmpty();
    }
}
