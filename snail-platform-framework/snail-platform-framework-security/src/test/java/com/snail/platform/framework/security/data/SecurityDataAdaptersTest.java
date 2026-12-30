package com.snail.platform.framework.security.data;

import static org.assertj.core.api.Assertions.assertThat;

import com.snail.platform.framework.data.audit.AuditActor;
import com.snail.platform.framework.data.tenant.TenantAccessAuthorizer;
import com.snail.platform.framework.data.tenant.TenantProvider;
import com.snail.platform.framework.security.config.SnailSecurityProperties;
import com.snail.platform.framework.security.context.DefaultSecurityContextFacade;
import com.snail.platform.framework.security.task.SnailIdentityHolder;
import com.snail.platform.framework.security.permission.PermissionChecker;
import com.snail.platform.framework.security.permission.PrincipalPermissionChecker;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.framework.security.principal.PrincipalType;
import com.snail.platform.framework.security.task.IdentityScope;
import com.snail.platform.framework.security.task.SystemIdentityManager;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * 安全模块为 framework-data 提供的窄接口适配测试。
 */
class SecurityDataAdaptersTest {

    private final DefaultSecurityContextFacade facade = new DefaultSecurityContextFacade();
    private final SnailSecurityProperties properties = new SnailSecurityProperties();

    private PlatformPrincipal user(long userId, long tenantId, Set<Long> authorizedTenants, Set<String> permissions) {
        return new PlatformPrincipal(PrincipalType.USER, userId, "sub-" + userId, "https://iam.test",
                "用户" + userId, tenantId, 20L, "erp-web", null, permissions, authorizedTenants);
    }

    private SystemIdentityManager systemManager() {
        SnailSecurityProperties.SystemPrincipalProperties system = new SnailSecurityProperties.SystemPrincipalProperties();
        system.setOperatorId(99L);
        system.setDisplayName("maintenance");
        system.setTenantIds(List.of(30L));
        properties.setSystemPrincipal(system);
        return new SystemIdentityManager(properties);
    }

    @AfterEach
    void cleanUp() {
        SnailIdentityHolder.clear();
    }

    @Test
    void auditActorProviderShouldExposeUserPrincipalAsAuditActor() {
        try (IdentityScope scope = IdentityScope.open(user(1001L, 10L, Set.of(), Set.of()))) {
            SecurityAuditActorProvider provider = new SecurityAuditActorProvider(facade);
            AuditActor actor = provider.currentActor();
            assertThat(actor).isNotNull();
            assertThat(actor.id()).isEqualTo(1001L);
            assertThat(actor.displayName()).isEqualTo("用户1001");
        }
    }

    @Test
    void auditActorProviderShouldFailClosedForMissingOrClientPrincipal() {
        SecurityAuditActorProvider provider = new SecurityAuditActorProvider(facade);
        // 无可信主体
        assertThat(provider.currentActor()).isNull();
        // client 主体没有用户身份
        try (IdentityScope scope = IdentityScope.open(new PlatformPrincipal(
                PrincipalType.CLIENT, null, "svc", "https://iam.test", null,
                10L, 20L, "erp-service", null, Set.of(), Set.of()))) {
            assertThat(provider.currentActor()).isNull();
        }
    }

    @Test
    void tenantProviderShouldReturnVerifiedTenantOrScopeBinding() {
        TenantProvider provider = new SecurityTenantProvider(facade);
        // 缺失时为空
        assertThat(provider.currentTenantId()).isNull();
        // 主体自身租户
        try (IdentityScope scope = IdentityScope.open(user(1L, 10L, Set.of(), Set.of()))) {
            assertThat(provider.currentTenantId()).isEqualTo(10L);
            // 受控执行入口显式绑定的租户优先
            try (IdentityScope inner = IdentityScope.open(user(1L, 10L, Set.of(30L), Set.of()), 30L)) {
                assertThat(provider.currentTenantId()).isEqualTo(30L);
            }
            assertThat(provider.currentTenantId()).isEqualTo(10L);
        }
        assertThat(provider.currentTenantId()).isNull();
    }

    @Test
    void tenantProviderShouldPreferDataLayerControlledScopedTenant() {
        try (IdentityScope scope = IdentityScope.open(user(1L, 10L, Set.of(), Set.of()))) {
            TenantProvider provider = new SecurityTenantProvider(facade, () -> 30L);
            assertThat(provider.currentTenantId()).isEqualTo(30L);
            // 无受控绑定时回退主体自身租户
            TenantProvider withoutControlled =
                    new SecurityTenantProvider(facade, () -> null);
            assertThat(withoutControlled.currentTenantId()).isEqualTo(10L);
        }
    }

    @Test
    void tenantAccessAuthorizerShouldAllowOnlyCurrentOrAuthorizedTenants() {
        SystemIdentityManager systemIdentityManager = systemManager();
        TenantAccessAuthorizer authorizer = new SecurityTenantAccessAuthorizer(facade, systemIdentityManager);
        // 缺少可信主体一律拒绝
        assertThat(authorizer.canAccess(new AuditActor(1001L, "用户1001"), 10L)).isFalse();
        try (IdentityScope scope = IdentityScope.open(user(1001L, 10L, Set.of(30L), Set.of()))) {
            // 当前租户放行
            assertThat(authorizer.canAccess(new AuditActor(1001L, "用户1001"), 10L)).isTrue();
            // IAM 签发授权集合内的租户放行
            assertThat(authorizer.canAccess(new AuditActor(1001L, "用户1001"), 30L)).isTrue();
            // 越权租户拒绝
            assertThat(authorizer.canAccess(new AuditActor(1001L, "用户1001"), 40L)).isFalse();
            // 操作者与当前主体不匹配拒绝
            assertThat(authorizer.canAccess(new AuditActor(2002L, "用户2002"), 10L)).isFalse();
            // 负数租户拒绝
            assertThat(authorizer.canAccess(new AuditActor(1001L, "用户1001"), -1L)).isFalse();
        }
    }

    @Test
    void tenantAccessAuthorizerShouldGateSystemPrincipalByConfiguredTenants() {
        SystemIdentityManager systemIdentityManager = systemManager();
        TenantAccessAuthorizer authorizer = new SecurityTenantAccessAuthorizer(facade, systemIdentityManager);
        try (IdentityScope scope = systemIdentityManager.openForTenant(30L)) {
            // 系统主体允许其配置的租户
            assertThat(authorizer.canAccess(new AuditActor(99L, "maintenance"), 30L)).isTrue();
            // 未配置的租户拒绝
            assertThat(authorizer.canAccess(new AuditActor(99L, "maintenance"), 40L)).isFalse();
        }
    }

    @Test
    void permissionCheckerShouldMatchExactlyWithoutImplicitAdmin() {
        PermissionChecker checker = new PrincipalPermissionChecker(facade);
        // 上下文缺失拒绝
        assertThat(checker.hasPermission("sales:order:read")).isFalse();
        assertThat(checker.hasAllPermissions(List.of())).isFalse();
        try (IdentityScope scope = IdentityScope.open(user(1L, 10L, Set.of(), Set.of("sales:order:read")))) {
            assertThat(checker.hasPermission("sales:order:read")).isTrue();
            assertThat(checker.hasPermission("sales:order:write")).isFalse();
            assertThat(checker.hasPermission(null)).isFalse();
            assertThat(checker.hasAllPermissions(List.of("sales:order:read"))).isTrue();
            assertThat(checker.hasAllPermissions(List.of("sales:order:read", "sales:order:write"))).isFalse();
        }
    }
}
