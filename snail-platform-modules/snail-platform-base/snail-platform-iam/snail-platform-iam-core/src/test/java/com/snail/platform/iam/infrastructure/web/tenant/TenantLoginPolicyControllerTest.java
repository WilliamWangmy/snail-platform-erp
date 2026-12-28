package com.snail.platform.iam.infrastructure.web.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.error.CommonErrorCode;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.iam.api.dto.auth.LoginPolicyView;
import com.snail.platform.iam.api.dto.auth.TenantLoginPolicyUpdateRequest;
import com.snail.platform.iam.application.tenant.TenantLoginPolicyService;
import com.snail.platform.iam.config.IamTenantContext;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/**
 * 租户登录策略接口的租户边界测试。
 */
class TenantLoginPolicyControllerTest {

    private TenantLoginPolicyService policyService;
    private IamTenantContext tenantContext;
    private TenantLoginPolicyController controller;

    /**
     * 构造只允许访问当前租户的控制器。
     */
    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        policyService = mock(TenantLoginPolicyService.class);
        tenantContext = mock(IamTenantContext.class);
        ObjectProvider<SecurityContextFacade> securityContexts = mock(ObjectProvider.class);
        SecurityContextFacade facade = mock(SecurityContextFacade.class);
        when(securityContexts.getIfAvailable()).thenReturn(facade);
        when(facade.currentPrincipal()).thenReturn(Optional.empty());
        when(tenantContext.requireTenantId()).thenReturn(7L);
        controller = new TenantLoginPolicyController(policyService, securityContexts, tenantContext);
    }

    /**
     * 当前租户可以查询自己的登录策略。
     */
    @Test
    void viewAllowsCurrentTenant() {
        when(policyService.view(7L)).thenReturn(new LoginPolicyView(7L, true, 3));

        assertThat(controller.view(7L).data().tenantId()).isEqualTo(7L);
        verify(policyService).view(7L);
    }

    /**
     * 读取其他租户策略返回 403 且不触发查询。
     */
    @Test
    void viewRejectsOtherTenant() {
        BizException error = catchThrowableOfType(() -> controller.view(8L), BizException.class);

        assertThat(error.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN);
        verify(policyService, never()).view(anyLong());
    }

    /**
     * 修改其他租户策略返回 403 且不触发更新或审计。
     */
    @Test
    void updateRejectsOtherTenant() {
        BizException error = catchThrowableOfType(
                () -> controller.update(8L, new TenantLoginPolicyUpdateRequest(true)),
                BizException.class);

        assertThat(error.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN);
        verify(policyService, never()).updatePolicy(anyLong(), anyBoolean(), any(), any());
    }

    /**
     * 当前租户更新策略时沿用缺失操作者的兼容语义。
     */
    @Test
    void updateAllowsCurrentTenant() {
        when(policyService.updatePolicy(7L, true, null, "unknown")).thenReturn(4);

        assertThat(controller.update(7L, new TenantLoginPolicyUpdateRequest(true)).data()).isEqualTo(4);
        verify(policyService).updatePolicy(7L, true, null, "unknown");
    }
}
