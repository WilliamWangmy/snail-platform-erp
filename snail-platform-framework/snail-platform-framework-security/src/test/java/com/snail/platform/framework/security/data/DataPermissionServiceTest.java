package com.snail.platform.framework.security.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.snail.platform.framework.security.principal.PlatformPrincipal;
import com.snail.platform.framework.security.principal.PrincipalType;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * 数据权限默认拒绝语义测试。
 */
class DataPermissionServiceTest {

    private DataPermissionRequest request() {
        PlatformPrincipal principal = new PlatformPrincipal(
                PrincipalType.USER, 1L, "sub", "https://iam.test", "张三", 10L, 20L,
                "erp-web", null, Set.of(), Set.of());
        return new DataPermissionRequest(principal, 10L, 20L, "sales.order", "read");
    }

    @Test
    void shouldValidateRequestModel() {
        assertThatThrownBy(() -> new DataPermissionRequest(null, 10L, 20L, "r", "read"))
                .isInstanceOf(IllegalArgumentException.class);
        PlatformPrincipal principal = new PlatformPrincipal(
                PrincipalType.USER, 1L, "sub", "https://iam.test", "张三", 10L, 20L,
                "erp-web", null, Set.of(), Set.of());
        assertThatThrownBy(() -> new DataPermissionRequest(principal, 0L, 20L, "r", "read"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DataPermissionRequest(principal, 10L, 20L, " ", "read"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldDenyWithoutProviders() {
        assertThat(new DataPermissionService(List.of()).evaluate(request()).allowed()).isFalse();
    }

    @Test
    void shouldDenyWhenNoProviderSupports() {
        // 两个提供者均不受理该请求：无匹配提供者时必须拒绝
        DataPermissionProvider notSupportingFirst = new DataPermissionProvider() {
            @Override
            public boolean supports(DataPermissionRequest request) {
                return false;
            }

            @Override
            public DataPermissionDecision decide(DataPermissionRequest request) {
                return DataPermissionDecision.allow(new DataPermissionScope.All());
            }
        };
        DataPermissionProvider notSupportingSecond = new DataPermissionProvider() {
            @Override
            public boolean supports(DataPermissionRequest request) {
                return false;
            }

            @Override
            public DataPermissionDecision decide(DataPermissionRequest request) {
                return DataPermissionDecision.allow(new DataPermissionScope.Self());
            }
        };
        DataPermissionService service = new DataPermissionService(List.of(notSupportingFirst, notSupportingSecond));
        assertThat(service.evaluate(request()).allowed()).isFalse();
    }

    @Test
    void shouldAllowExplicitAllowWithScope() {
        DataPermissionProvider provider = new DataPermissionProvider() {
            @Override
            public boolean supports(DataPermissionRequest request) {
                return true;
            }

            @Override
            public DataPermissionDecision decide(DataPermissionRequest request) {
                return DataPermissionDecision.allow(Set.of(
                        new DataPermissionScope.Self(), new DataPermissionScope.Department(7L)));
            }
        };
        DataPermissionDecision decision = new DataPermissionService(List.of(provider)).evaluate(request());
        assertThat(decision.allowed()).isTrue();
        assertThat(decision.scopes()).hasSize(2);
    }

    @Test
    void shouldDenyOnProviderException() {
        DataPermissionProvider provider = new DataPermissionProvider() {
            @Override
            public boolean supports(DataPermissionRequest request) {
                return true;
            }

            @Override
            public DataPermissionDecision decide(DataPermissionRequest request) {
                throw new IllegalStateException("rule engine exploded");
            }
        };
        assertThat(new DataPermissionService(List.of(provider)).evaluate(request()).allowed()).isFalse();
    }

    @Test
    void shouldDenyOnConflictingProviders() {
        // 两个提供者同时受理同一请求属于规则冲突，不得取并集放宽
        DataPermissionProvider first = new DataPermissionProvider() {
            @Override
            public boolean supports(DataPermissionRequest request) {
                return true;
            }

            @Override
            public DataPermissionDecision decide(DataPermissionRequest request) {
                return DataPermissionDecision.allow(new DataPermissionScope.All());
            }
        };
        DataPermissionProvider second = new DataPermissionProvider() {
            @Override
            public boolean supports(DataPermissionRequest request) {
                return true;
            }

            @Override
            public DataPermissionDecision decide(DataPermissionRequest request) {
                return DataPermissionDecision.deny();
            }
        };
        assertThat(new DataPermissionService(List.of(first, second)).evaluate(request()).allowed()).isFalse();
    }

    @Test
    void shouldDenyWhenProviderReturnsNull() {
        DataPermissionProvider provider = new DataPermissionProvider() {
            @Override
            public boolean supports(DataPermissionRequest request) {
                return true;
            }

            @Override
            public DataPermissionDecision decide(DataPermissionRequest request) {
                return null;
            }
        };
        assertThat(new DataPermissionService(List.of(provider)).evaluate(request()).allowed()).isFalse();
    }

    @Test
    void shouldValidateScopeModels() {
        assertThatThrownBy(() -> new DataPermissionScope.Organizations(Set.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DataPermissionScope.Customers(Set.of(1L, 1L)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DataPermissionScope.Organizations(Set.of(0L)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DataPermissionScope.Department(0L))
                .isInstanceOf(IllegalArgumentException.class);
        // 允许决策必须携带至少一个范围
        assertThatThrownBy(() -> new DataPermissionDecision(true, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(new DataPermissionDecision(false, List.of()).scopes()).isEmpty();
        assertThat(new DataPermissionScope.Organizations(Set.of(3L, 4L)).organizationIds())
                .containsExactlyInAnyOrder(3L, 4L);
    }
}
