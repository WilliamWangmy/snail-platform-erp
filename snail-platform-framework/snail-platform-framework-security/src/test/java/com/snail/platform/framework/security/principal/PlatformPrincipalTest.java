package com.snail.platform.framework.security.principal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 平台主体契约校验测试。
 */
class PlatformPrincipalTest {

    private PlatformPrincipal userPrincipal() {
        return new PlatformPrincipal(
                PrincipalType.USER, 1001L, "sub-abc", "https://iam.example.com", "张三",
                10L, 20L, "erp-web", Instant.now().plusSeconds(300),
                Set.of("sales:order:read", "sales:order:write"), Set.of(30L));
    }

    @Test
    void shouldBuildValidUserPrincipal() {
        PlatformPrincipal principal = userPrincipal();
        assertThat(principal.principalType()).isEqualTo(PrincipalType.USER);
        assertThat(principal.hasPermission("sales:order:read")).isTrue();
        assertThat(principal.hasPermission("order.delete")).isFalse();
        assertThat(principal.hasPermission(null)).isFalse();
        assertThat(principal.hasPermission("  ")).isFalse();
    }

    @Test
    void shouldRejectUserWithoutUserId() {
        assertThatThrownBy(() -> new PlatformPrincipal(
                PrincipalType.USER, null, "sub", "https://iam.example.com", "张三",
                10L, 20L, "erp-web", null, Set.of(), Set.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("userId");
    }

    @Test
    void shouldRejectClientCarryingUserId() {
        assertThatThrownBy(() -> new PlatformPrincipal(
                PrincipalType.CLIENT, 1001L, "sub", "https://iam.example.com", null,
                10L, 20L, "erp-service", null, Set.of(), Set.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("client");
    }

    @Test
    void shouldRejectNonPositiveTenantId() {
        assertThatThrownBy(() -> new PlatformPrincipal(
                PrincipalType.USER, 1L, "sub", "https://iam.example.com", "张三",
                0L, 20L, "erp-web", null, Set.of(), Set.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("tenantId");
    }

    @Test
    void shouldRejectLongDisplayName() {
        assertThatThrownBy(() -> new PlatformPrincipal(
                PrincipalType.USER, 1L, "sub", "https://iam.example.com", "x".repeat(65),
                10L, 20L, "erp-web", null, Set.of(), Set.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("64");
    }

    @Test
    void shouldRejectBlankPermissionCode() {
        assertThatThrownBy(() -> new PlatformPrincipal(
                PrincipalType.USER, 1L, "sub", "https://iam.example.com", "张三",
                10L, 20L, "erp-web", null, Set.of("sales:order:read", " "), Set.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("permissions");
    }

    @Test
    void shouldRejectInvalidAuthorizedTenantIds() {
        assertThatThrownBy(() -> new PlatformPrincipal(
                PrincipalType.USER, 1L, "sub", "https://iam.example.com", "张三",
                10L, 20L, "erp-web", null, Set.of(), Set.of(0L)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("authorizedTenantIds");
    }

    @Test
    void shouldBuildSystemPrincipalWithNullableTenant() {
        PlatformPrincipal system = new PlatformPrincipal(
                PrincipalType.SYSTEM, 99L, "system-principal", "local", "maintenance",
                null, null, "system", null, Set.of(), Set.of());
        assertThat(system.principalType()).isEqualTo(PrincipalType.SYSTEM);
        assertThat(system.tenantId()).isNull();
    }

    @Test
    void shouldRejectInvalidSystemPrincipalFields() {
        assertThatThrownBy(() -> new PlatformPrincipal(
                PrincipalType.SYSTEM, null, "system-principal", "local", "maintenance",
                null, null, "system", null, Set.of(), Set.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("userId");
        assertThatThrownBy(() -> new PlatformPrincipal(
                PrincipalType.SYSTEM, 99L, "system-principal", "local", " ",
                null, null, "system", null, Set.of(), Set.of()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("displayName");
    }

    @Test
    void shouldDefaultCollectionsToEmpty() {
        PlatformPrincipal principal = new PlatformPrincipal(
                PrincipalType.CLIENT, null, "sub", "https://iam.example.com", null,
                10L, 20L, "erp-service", null, null, null);
        assertThat(principal.permissions()).isEmpty();
        assertThat(principal.authorizedTenantIds()).isEmpty();
    }
}
