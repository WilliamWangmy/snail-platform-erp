package com.snail.platform.framework.security.permission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.framework.security.principal.PrincipalType;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 资源实例级权限默认拒绝契约测试。
 */
class ResourceInstancePermissionServiceTest {

    private PlatformPrincipal principal() {
        return new PlatformPrincipal(PrincipalType.USER, 1L, "sub", "https://iam.test", "张三",
                10L, 20L, "erp-web", null, Set.of(), Set.of());
    }

    private ResourceInstancePermissionRequest request() {
        return new ResourceInstancePermissionRequest(
                principal(), 10L, 20L, "sales.order", "read", new Object());
    }

    @Test
    void shouldValidateRequestModel() {
        assertThatThrownBy(() -> new ResourceInstancePermissionRequest(null, 10L, 20L, "r", "read", "i"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ResourceInstancePermissionRequest(principal(), 0L, 20L, "r", "read", "i"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ResourceInstancePermissionRequest(principal(), 10L, 0L, "r", "read", "i"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ResourceInstancePermissionRequest(principal(), 10L, 20L, " ", "read", "i"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ResourceInstancePermissionRequest(principal(), 10L, 20L, "r", " ", "i"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ResourceInstancePermissionRequest(principal(), 10L, 20L, "r", "read", null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldDenyWhenNoCheckerRegistered() {
        assertThat(new ResourceInstancePermissionService(List.of()).check(request()).allowed()).isFalse();
    }

    @Test
    void shouldDenyWhenNoCheckerSupportsRequest() {
        ResourceInstancePermissionChecker checker = new ResourceInstancePermissionChecker() {
            @Override
            public boolean supports(ResourceInstancePermissionRequest request) {
                return false;
            }

            @Override
            public ResourceInstancePermissionDecision check(ResourceInstancePermissionRequest request) {
                return ResourceInstancePermissionDecision.allow();
            }
        };
        assertThat(new ResourceInstancePermissionService(List.of(checker)).check(request()).allowed()).isFalse();
    }

    @Test
    void shouldAllowExplicitAllowDecision() {
        ResourceInstancePermissionChecker checker = new ResourceInstancePermissionChecker() {
            @Override
            public boolean supports(ResourceInstancePermissionRequest request) {
                return true;
            }

            @Override
            public ResourceInstancePermissionDecision check(ResourceInstancePermissionRequest request) {
                return ResourceInstancePermissionDecision.allow();
            }
        };
        assertThat(new ResourceInstancePermissionService(List.of(checker)).check(request()).allowed()).isTrue();
    }

    @Test
    void shouldDenyOnConflictingCheckersAndFailures() {
        ResourceInstancePermissionChecker allow = new ResourceInstancePermissionChecker() {
            @Override
            public boolean supports(ResourceInstancePermissionRequest request) {
                return true;
            }

            @Override
            public ResourceInstancePermissionDecision check(ResourceInstancePermissionRequest request) {
                return ResourceInstancePermissionDecision.allow();
            }
        };
        ResourceInstancePermissionChecker deny = new ResourceInstancePermissionChecker() {
            @Override
            public boolean supports(ResourceInstancePermissionRequest request) {
                return true;
            }

            @Override
            public ResourceInstancePermissionDecision check(ResourceInstancePermissionRequest request) {
                return ResourceInstancePermissionDecision.deny();
            }
        };
        assertThat(new ResourceInstancePermissionService(List.of(allow, deny)).check(request()).allowed()).isFalse();

        ResourceInstancePermissionChecker throwing = new ResourceInstancePermissionChecker() {
            @Override
            public boolean supports(ResourceInstancePermissionRequest request) {
                return true;
            }

            @Override
            public ResourceInstancePermissionDecision check(ResourceInstancePermissionRequest request) {
                throw new IllegalStateException("rule engine exploded");
            }
        };
        assertThat(new ResourceInstancePermissionService(List.of(throwing)).check(request()).allowed()).isFalse();
        assertThat(new ResourceInstancePermissionService(List.of()).check(null).allowed()).isFalse();
    }
}
