package com.snail.platform.framework.security.task;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.snail.platform.framework.security.config.SnailSecurityProperties;
import com.snail.platform.framework.security.context.SnailIdentityHolder;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.framework.security.principal.PrincipalType;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * 系统主体身份绑定测试。
 */
class SystemIdentityManagerTest {

    private final SnailSecurityProperties properties = new SnailSecurityProperties();

    private SystemIdentityManager manager() {
        return new SystemIdentityManager(properties);
    }

    private SnailSecurityProperties.SystemPrincipalProperties configure() {
        SnailSecurityProperties.SystemPrincipalProperties system = new SnailSecurityProperties.SystemPrincipalProperties();
        system.setOperatorId(99L);
        system.setDisplayName(" maintenance ");
        system.setTenantIds(List.of(5L, 6L));
        properties.setSystemPrincipal(system);
        return system;
    }

    @AfterEach
    void cleanUp() {
        SnailIdentityHolder.clear();
    }

    @Test
    void shouldRejectUnconfiguredSystemPrincipal() {
        assertThat(manager().isConfigured()).isFalse();
        assertThatThrownBy(() -> manager().openForTenant(5L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("system principal is not configured");
    }

    @Test
    void shouldOpenScopeForAllowedTenant() {
        configure();
        SystemIdentityManager identityManager = manager();
        try (IdentityScope scope = identityManager.openForTenant(5L)) {
            assertThat(identityManager.isConfigured()).isTrue();
            PlatformPrincipal principal = new com.snail.platform.framework.security.context.DefaultSecurityContextFacade()
                    .currentPrincipal().orElseThrow();
            assertThat(principal.principalType()).isEqualTo(PrincipalType.SYSTEM);
            assertThat(principal.userId()).isEqualTo(99L);
            assertThat(principal.displayName()).isEqualTo("maintenance");
            assertThat(principal.tenantId()).isNull();
            // 作用域显式绑定租户
            assertThat(new com.snail.platform.framework.security.context.DefaultSecurityContextFacade()
                    .currentTenantId()).contains(5L);
        }
        assertThat(SnailIdentityHolder.get()).isNull();
    }

    @Test
    void shouldRejectTenantOutsideAllowlist() {
        configure();
        assertThatThrownBy(() -> manager().openForTenant(7L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not allowed");
        assertThatThrownBy(() -> manager().openForTenant(0L))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldAllowGlobalScopeOnlyWhenConfigured() {
        // 未开启全局范围
        configure();
        assertThatThrownBy(() -> manager().openGlobal())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("all-tenants");
        // 开启全局范围后放行
        properties.getSystemPrincipal().setAllTenants(true);
        try (IdentityScope scope = manager().openGlobal()) {
            assertThat(manager().canOperateTenant(12345L)).isTrue();
        }
    }

    @Test
    void shouldValidatePrincipalMatchForTenantOperation() {
        configure();
        SystemIdentityManager identityManager = manager();
        PlatformPrincipal systemPrincipal = identityManager.systemPrincipal();
        assertThat(identityManager.canOperateTenant(systemPrincipal, 5L)).isTrue();
        assertThat(identityManager.canOperateTenant(systemPrincipal, 7L)).isFalse();
        // 冒用的系统主体必须拒绝
        PlatformPrincipal forged = new PlatformPrincipal(
                PrincipalType.SYSTEM, 100L, "forged", "local", "forged", null, null,
                "system", null, java.util.Set.of(), java.util.Set.of());
        assertThat(identityManager.canOperateTenant(forged, 5L)).isFalse();
        // 用户主体不走系统主体通道
        PlatformPrincipal user = new PlatformPrincipal(
                PrincipalType.USER, 1L, "sub", "https://iam.test", "张三", 10L, 20L,
                "erp-web", null, java.util.Set.of(), java.util.Set.of());
        assertThat(identityManager.canOperateTenant(user, 5L)).isFalse();
    }
}
