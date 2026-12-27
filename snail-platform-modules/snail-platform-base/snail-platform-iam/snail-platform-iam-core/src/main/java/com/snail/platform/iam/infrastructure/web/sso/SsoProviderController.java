package com.snail.platform.iam.infrastructure.web.sso;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.iam.api.dto.sso.SsoProviderView;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.sso.SsoProviderMapper;
import com.snail.platform.iam.infrastructure.persistence.po.sso.SsoProviderPo;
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

    /** 模块级 Mapper 获取入口，所有 Mapper 经 IAM 专属 SqlSessionTemplate 代理访问。 */
    private final IamPersistence persistence;

    /**
     * 创建提供方控制器。
     *
     * @param persistence 模块级 Mapper 获取入口
     */
    public SsoProviderController(IamPersistence persistence) {
        this.persistence = persistence;
    }

    /**
     * 获取提供方 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return SsoProviderMapper 代理
     */
    private SsoProviderMapper providerMapper() {
        return persistence.mapper(SsoProviderMapper.class);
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
        List<SsoProviderView> items = providerMapper().selectList(new LambdaQueryWrapper<SsoProviderPo>()
                        .orderByAsc(SsoProviderPo::getCode)).stream()
                .map(SsoProviderController::toView).toList();
        return ApiResponse.success(items);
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
        SsoProviderPo po = providerMapper().selectOne(new LambdaQueryWrapper<SsoProviderPo>()
                .eq(SsoProviderPo::getCode, code));
        if (po == null) {
            throw new BizException(IamErrorCode.SSO_PROVIDER_NOT_FOUND);
        }
        return ApiResponse.success(toView(po));
    }

    /**
     * PO → 视图映射；只暴露可公开字段，不回显端点机密。
     *
     * @param po 提供方 PO
     * @return 提供方视图
     */
    static SsoProviderView toView(SsoProviderPo po) {
        return new SsoProviderView(po.getCode(), po.getProviderType(), po.getDisplayName(),
                po.getAuthorizationUrl(), po.getScopes(), po.getStatus());
    }
}
