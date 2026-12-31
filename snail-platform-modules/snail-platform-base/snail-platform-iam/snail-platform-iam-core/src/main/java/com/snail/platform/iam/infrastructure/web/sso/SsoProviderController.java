package com.snail.platform.iam.infrastructure.web.sso;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.iam.api.dto.sso.SsoProviderView;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.domain.repository.SsoProviderRepository;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * SSO 提供方目录查询接口（详细设计 §7.4）；密钥类字段一律不回显。
 */
@RestController
@RequestMapping("/api/v1/iam/sso")
public class SsoProviderController {

    /** SSO 提供方持久化仓库。 */
    private final SsoProviderRepository ssoProviderRepository;

    /**
     * 创建提供方控制器。
     *
     * @param ssoProviderRepository SSO 提供方持久化仓库
     */
    public SsoProviderController(SsoProviderRepository ssoProviderRepository) {
        this.ssoProviderRepository = ssoProviderRepository;
    }

    /**
     * 查询全部已注册提供方（含停用，便于管理端展示全量）。
     *
     * <p>GET /api/v1/iam/sso/providers，权限 iam:sso:view。</p>
     *
     * @return 提供方视图列表
     */
    @GetMapping("/providers")
    @RequiresPermission("iam:sso:view")
    public ApiResponse<List<SsoProviderView>> list() {
        return ApiResponse.success(ssoProviderRepository.listAll());
    }

    /**
     * 按编码查询提供方详情。
     *
     * <p>GET /api/v1/iam/sso/providers/{code}，权限 iam:sso:view。</p>
     *
     * @param code 提供方编码
     * @return 提供方视图
     */
    @GetMapping("/providers/{code}")
    @RequiresPermission("iam:sso:view")
    public ApiResponse<SsoProviderView> get(@PathVariable String code) {
        SsoProviderView view = ssoProviderRepository.findByCode(code);
        if (view == null) {
            throw new BizException(IamErrorCode.SSO_PROVIDER_NOT_FOUND);
        }
        return ApiResponse.success(view);
    }
}
