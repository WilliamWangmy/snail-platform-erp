package com.snail.platform.framework.security.task;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.snail.platform.framework.security.context.DefaultSecurityContextFacade;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.context.SnailIdentityHolder;
import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.framework.security.principal.PrincipalType;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * 显式身份作用域测试：打开/恢复、嵌套、异常退出与跨线程关闭拒绝。
 */
class IdentityScopeTest {

    private final SecurityContextFacade facade = new DefaultSecurityContextFacade();

    private PlatformPrincipal principal(long userId, long tenantId) {
        return new PlatformPrincipal(PrincipalType.USER, userId, "sub-" + userId,
                "https://iam.test", "用户" + userId, tenantId, 20L, "erp-web",
                null, java.util.Set.of(), java.util.Set.of());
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
    void shouldOverrideTenantWithinScope() {
        try (IdentityScope scope = IdentityScope.open(principal(1L, 10L), 30L)) {
            assertThat(facade.currentTenantId()).contains(30L);
            // 主体自身法人上下文保持不变
            assertThat(facade.currentLegalEntityId()).contains(20L);
        }
        assertThat(facade.currentTenantId()).isEmpty();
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
