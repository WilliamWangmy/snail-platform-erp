package com.snail.platform.framework.security.task;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.snail.platform.framework.security.config.SnailSecurityProperties;
import com.snail.platform.framework.security.context.DefaultSecurityContextFacade;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.framework.security.principal.PrincipalType;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * 显式身份作用域测试：打开/恢复、嵌套、异常退出、跨线程关闭拒绝与按主体类型的租户授权约束。
 */
class IdentityScopeTest {

    private final SecurityContextFacade facade = new DefaultSecurityContextFacade();

    private PlatformPrincipal principal(long userId, long tenantId) {
        return principal(userId, tenantId, Set.of());
    }

    private PlatformPrincipal principal(long userId, long tenantId, Set<Long> authorizedTenantIds) {
        return new PlatformPrincipal(PrincipalType.USER, userId, "sub-" + userId,
                "https://iam.test", "用户" + userId, tenantId, 20L, "erp-web",
                null, Set.of(), authorizedTenantIds);
    }

    private PlatformPrincipal client(long tenantId, Set<Long> authorizedTenantIds) {
        return new PlatformPrincipal(PrincipalType.CLIENT, null, "svc", "https://iam.test", null,
                tenantId, 20L, "erp-service", null, Set.of(), authorizedTenantIds);
    }

    private SystemIdentityManager systemManager() {
        SnailSecurityProperties properties = new SnailSecurityProperties();
        SnailSecurityProperties.SystemPrincipalProperties system =
                new SnailSecurityProperties.SystemPrincipalProperties();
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
    void shouldBindAndRestoreOnClose() {
        try (IdentityScope scope = IdentityScope.open(principal(1L, 10L))) {
            assertThat(facade.currentPrincipal()).isPresent();
            assertThat(facade.currentTenantId()).contains(10L);
        }
        assertThat(SnailIdentityHolder.get()).isNull();
        assertThat(facade.currentPrincipal()).isEmpty();
    }

    @Test
    void shouldOverrideTenantWithinAuthorizedScope() {
        try (IdentityScope scope = IdentityScope.open(principal(1L, 10L, Set.of(30L)), 30L)) {
            assertThat(facade.currentTenantId()).contains(30L);
            // 主体自身法人上下文保持不变
            assertThat(facade.currentLegalEntityId()).contains(20L);
        }
        assertThat(facade.currentTenantId()).isEmpty();
        assertThat(SnailIdentityHolder.get()).isNull();
    }

    @Test
    void shouldAllowUserExplicitOwnTenant() {
        try (IdentityScope scope = IdentityScope.open(principal(1L, 10L), 10L)) {
            assertThat(facade.currentTenantId()).contains(10L);
        }
        assertThat(SnailIdentityHolder.get()).isNull();
    }

    @Test
    void shouldRejectUserTenantOutsideAuthorizedSet() {
        PlatformPrincipal user = principal(1L, 10L, Set.of(31L));
        assertThatThrownBy(() -> IdentityScope.open(user, 30L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not allowed to bind tenant");
        assertThat(SnailIdentityHolder.get()).isNull();
    }

    @Test
    void shouldRejectUserTenantWhenAuthorizedSetMissing() {
        PlatformPrincipal user = principal(1L, 10L);
        assertThatThrownBy(() -> IdentityScope.open(user, 30L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not allowed to bind tenant");
        assertThatThrownBy(() -> IdentityScope.open(user, 0L))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(SnailIdentityHolder.get()).isNull();
    }

    @Test
    void shouldPreserveOuterBindingWhenNestedOpenIsRejected() {
        try (IdentityScope outer = IdentityScope.open(principal(1L, 10L, Set.of(30L)), 30L)) {
            assertThat(facade.currentTenantId()).contains(30L);
            // 内层主体未被授权租户 30，打开失败不得破坏外层绑定
            assertThatThrownBy(() -> IdentityScope.open(principal(2L, 20L), 30L))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThat(facade.currentPrincipal().orElseThrow().userId()).isEqualTo(1L);
            assertThat(facade.currentTenantId()).contains(30L);
            // 内层不能借外层授权绑定 30；可绑定自身租户 20
            try (IdentityScope inner = IdentityScope.open(principal(2L, 20L), 20L)) {
                assertThat(facade.currentTenantId()).contains(20L);
            }
            assertThat(facade.currentTenantId()).contains(30L);
        }
        assertThat(SnailIdentityHolder.get()).isNull();
    }

    @Test
    void clientPrincipalShouldOnlyBindItsOwnTenant() {
        try (IdentityScope scope = IdentityScope.open(client(10L, Set.of(30L)), 10L)) {
            assertThat(facade.currentTenantId()).contains(10L);
        }
        // client 主体即使令牌带 authorized_tenant_ids 也不能借显式作用域跨租户
        assertThatThrownBy(() -> IdentityScope.open(client(10L, Set.of(30L)), 30L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("own tenant");
        assertThat(SnailIdentityHolder.get()).isNull();
    }

    @Test
    void shouldRejectSystemPrincipalViaPublicOpen() {
        SystemIdentityManager manager = systemManager();
        PlatformPrincipal system = manager.systemPrincipal();
        assertThatThrownBy(() -> IdentityScope.open(system, 30L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SystemIdentityManager");
        assertThatThrownBy(() -> IdentityScope.open(system))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SystemIdentityManager");
        assertThat(SnailIdentityHolder.get()).isNull();
        // 经 SystemIdentityManager 的合法系统作用域仍可使用
        try (IdentityScope scope = manager.openForTenant(30L)) {
            assertThat(facade.currentTenantId()).contains(30L);
        }
        assertThat(SnailIdentityHolder.get()).isNull();
    }

    @Test
    void shouldRestoreOuterBindingOnNestedClose() {
        try (IdentityScope outer = IdentityScope.open(principal(1L, 10L))) {
            try (IdentityScope inner = IdentityScope.open(principal(2L, 20L))) {
                assertThat(facade.currentPrincipal().orElseThrow().userId()).isEqualTo(2L);
            }
            // 内层关闭后恢复外层绑定
            assertThat(facade.currentPrincipal().orElseThrow().userId()).isEqualTo(1L);
            assertThat(facade.currentTenantId()).contains(10L);
        }
        assertThat(SnailIdentityHolder.get()).isNull();
    }

    @Test
    void shouldRestoreBindingOnExceptionExit() {
        assertThatThrownBy(() -> {
            try (IdentityScope scope = IdentityScope.open(principal(1L, 10L))) {
                throw new IllegalStateException("boom");
            }
        }).isInstanceOf(IllegalStateException.class);
        assertThat(SnailIdentityHolder.get()).isNull();
    }

    @Test
    void shouldRejectCloseFromDifferentThread() throws Exception {
        IdentityScope scope = IdentityScope.open(principal(1L, 10L));
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            CompletableFuture<Void> future = CompletableFuture.runAsync(scope::close, executor);
            assertThatThrownBy(future::join).hasCauseInstanceOf(IllegalStateException.class);
        } finally {
            executor.shutdownNow();
            scope.close();
        }
        // 跨线程关闭失败不得把 closed 置位，原线程仍须能够清理绑定
        assertThat(SnailIdentityHolder.get()).isNull();
    }

    @Test
    void shouldNotLeakBindingToPooledThreadReuse() throws Exception {
        PlatformPrincipal bound = principal(1L, 10L);
        ExecutorService executor = Executors.newFixedThreadPool(1);
        try {
            // 任务内打开作用域并正确关闭
            CompletableFuture.runAsync(() -> {
                try (IdentityScope ignored = IdentityScope.open(bound)) {
                    assertThat(facade.currentPrincipal()).isPresent();
                }
            }, executor).join();
            // 线程复用后不得残留上一任务身份
            CompletableFuture<Long> leaked = CompletableFuture.supplyAsync(
                    () -> facade.currentPrincipal().map(PlatformPrincipal::userId).orElse(null), executor);
            assertThat(leaked.join()).isNull();
        } finally {
            executor.shutdownNow();
        }
    }
}
