package com.snail.platform.iam.application.tenant;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.iam.api.dto.auth.LoginMethodsResponse;
import com.snail.platform.iam.api.dto.auth.LoginPolicyView;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.application.audit.IamAuditWriter;
import com.snail.platform.iam.config.IamProperties;
import com.snail.platform.iam.domain.model.TenantData;
import com.snail.platform.iam.domain.repository.TenantRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 租户登录策略服务：本地登录开关的读取、变更与审计（详细设计 §4.4）。
 *
 * <p>策略单行直读无缓存，变更即时生效；平台级租户表已退出租户拦截器。</p>
 */
@Component
public class TenantLoginPolicyService {

    /** 租户持久化仓库。 */
    private final TenantRepository tenantRepository;
    /** 审计写入器。 */
    private final IamAuditWriter audit;
    /** IAM 配置，OIDC 模式可用性判定用。 */
    private final IamProperties properties;

    /**
     * 创建租户登录策略服务。
     *
     * @param tenantRepository 租户持久化仓库
     * @param audit 审计写入器
     * @param properties IAM 配置
     */
    public TenantLoginPolicyService(TenantRepository tenantRepository, IamAuditWriter audit, IamProperties properties) {
        this.tenantRepository = tenantRepository;
        this.audit = audit;
        this.properties = properties;
    }

    /**
     * 登录状态机准入校验：租户停用或未启用本地登录即拒绝。
     *
     * @param tenant 目标租户
     */
    public void requireLocalLoginEnabled(TenantData tenant) {
        boolean enabled = tenant.getLocalLoginEnabled() != null && tenant.getLocalLoginEnabled() == 1
                && "ENABLED".equals(tenant.getStatus());
        if (!enabled) {
            throw new BizException(IamErrorCode.LOGIN_METHOD_DISABLED);
        }
    }

    /**
     * 组装租户可用登录模式清单：PASSWORD 取租户开关，OIDC 取认证端点配置。
     *
     * @param tenantCode 租户编码，可选；未知租户返回空清单，不泄露租户存在性
     * @return 模式清单响应
     */
    public LoginMethodsResponse loginMethods(String tenantCode) {
        TenantData tenant = null;
        if (tenantCode != null && !tenantCode.isBlank()) {
            tenant = tenantRepository.findByCode(tenantCode);
        }
        List<LoginMethodsResponse.LoginMethod> methods = new ArrayList<>();
        if (tenant != null) {
            boolean passwordEnabled = tenant.getLocalLoginEnabled() != null && tenant.getLocalLoginEnabled() == 1
                    && "ENABLED".equals(tenant.getStatus());
            if (passwordEnabled) {
                methods.add(new LoginMethodsResponse.LoginMethod("PASSWORD", true, "/api/v1/iam/auth/login"));
            }
            boolean oidcEnabled = properties.getAuth().getAuthorizationUri() != null
                    && !properties.getAuth().getAuthorizationUri().isBlank();
            if (oidcEnabled) {
                methods.add(new LoginMethodsResponse.LoginMethod("OIDC", true, "/api/v1/iam/auth/login-url"));
            }
        }
        return new LoginMethodsResponse(tenant == null ? null : tenant.getCode(), methods);
    }

    /**
     * 读取登录策略视图。
     *
     * @param tenantId 租户 ID
     * @return 策略视图
     */
    public LoginPolicyView view(long tenantId) {
        TenantData tenant = requireTenant(tenantId);
        boolean enabled = tenant.getLocalLoginEnabled() != null && tenant.getLocalLoginEnabled() == 1;
        return new LoginPolicyView(tenantId, enabled, tenant.getVersion() == null ? 0 : tenant.getVersion());
    }

    /**
     * 更新本地登录开关：乐观锁变更并写策略变更审计；并发冲突由调用方重试。
     *
     * @param tenantId 租户 ID
     * @param localLoginEnabled 目标开关值
     * @param operatorId 操作者账号 ID
     * @param operatorName 操作者主体标识
     * @return 新版本号；租户不存在返回 -1
     */
    public int updatePolicy(long tenantId, boolean localLoginEnabled, Long operatorId, String operatorName) {
        TenantData tenant = requireTenant(tenantId);
        int expectedVersion = tenant.getVersion() == null ? 0 : tenant.getVersion();
        int updated = tenantRepository.updateLoginPolicy(tenantId, expectedVersion,
                localLoginEnabled ? 1 : 0, operatorId, Instant.now());
        if (updated == 0) {
            throw new BizException(IamErrorCode.VERSION_CONFLICT);
        }
        // 策略变更必须留痕：操作者、旧值与新值
        audit.writePlatformEvent("LOGIN_POLICY_CHANGE", operatorId, operatorName, "SUCCESS",
                "{\"tenantId\":" + tenantId + ",\"localLoginEnabled\":" + localLoginEnabled
                        + ",\"previousVersion\":" + expectedVersion + "}");
        return expectedVersion + 1;
    }

    /**
     * 加载租户；不存在或已删除抛 404 语义错误。
     *
     * @param tenantId 租户 ID
     * @return 租户数据
     */
    private TenantData requireTenant(long tenantId) {
        TenantData tenant = tenantRepository.findById(tenantId);
        if (tenant == null) {
            throw new BizException(IamErrorCode.ACCOUNT_NOT_FOUND);
        }
        return tenant;
    }
}
