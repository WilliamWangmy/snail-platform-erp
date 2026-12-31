package com.snail.platform.iam.infrastructure.web.sso;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.context.SecurityContextFacade;
import com.snail.platform.framework.security.permission.NoPermissionRequired;
import com.snail.platform.iam.api.dto.sso.AccountIdentityView;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.config.IamTenantContext;
import com.snail.platform.iam.domain.repository.AccountIdentityRepository;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 本人外部身份绑定查询接口（详细设计 §7.4）；认证即可，仅能查看自身绑定。
 */
@RestController
@RequestMapping("/api/v1/iam/sso")
public class SsoIdentityController {

    /** 账号外部身份绑定持久化仓库。 */
    private final AccountIdentityRepository accountIdentityRepository;
    /** 可信租户上下文。 */
    private final IamTenantContext tenantContext;
    /** 安全上下文门面提供者，取当前主体 uid（ObjectProvider 延迟解析）。 */
    private final ObjectProvider<SecurityContextFacade> securityContextProvider;

    /**
     * 创建身份绑定控制器。
     *
     * @param accountIdentityRepository 账号外部身份绑定持久化仓库
     * @param tenantContext 租户上下文
     * @param securityContextProvider 安全上下文门面提供者
     */
    public SsoIdentityController(AccountIdentityRepository accountIdentityRepository,
                                 IamTenantContext tenantContext,
                                 ObjectProvider<SecurityContextFacade> securityContextProvider) {
        this.accountIdentityRepository = accountIdentityRepository;
        this.tenantContext = tenantContext;
        this.securityContextProvider = securityContextProvider;
    }

    /**
     * 查询本人的全部外部身份绑定（含已撤销，便于本人核对历史）。
     *
     * <p>GET /api/v1/iam/sso/identities，认证即可（authenticated-self）。</p>
     *
     * @return 本人绑定视图列表
     */
    @NoPermissionRequired
    @GetMapping("/identities")
    public ApiResponse<List<AccountIdentityView>> listMine() {
        long tenantId = tenantContext.requireTenantId();
        Long accountId = securityContextProvider.getIfAvailable() == null ? null
                : securityContextProvider.getIfAvailable().currentPrincipal()
                        .map(principal -> principal.userId()).orElse(null);
        if (accountId == null) {
            throw new BizException(IamErrorCode.REQUEST_INVALID);
        }
        return ApiResponse.success(accountIdentityRepository.listByAccount(tenantId, accountId));
    }
}
