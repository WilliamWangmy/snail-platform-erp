package com.snail.platform.iam.application.permission;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.iam.api.dto.permission.PermissionRegisterRequest;
import com.snail.platform.iam.api.dto.permission.PermissionView;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.application.audit.IamAuditWriter;
import com.snail.platform.iam.domain.PermissionCodePolicy;
import com.snail.platform.iam.domain.model.PermissionData;
import com.snail.platform.iam.domain.repository.PermissionRepository;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 权限码注册中心应用服务：全域权限码注册与启停；码创建后不可改（详细设计 §7.2）。
 */
@Component
public class PermissionApplicationService {

    /** 权限码持久化仓库。 */
    private final PermissionRepository permissionRepository;

    /** 权限码策略。 */
    private final PermissionCodePolicy codePolicy;
    /** 审计写入器（平台级审计）。 */
    private final IamAuditWriter audit;

    /**
     * 创建权限码应用服务。
     *
     * @param codePolicy 权限码策略
     * @param audit 审计写入器
     * @param permissionRepository 权限码持久化仓库
     */
    public PermissionApplicationService(PermissionRepository permissionRepository,
                        PermissionCodePolicy codePolicy,
                        IamAuditWriter audit) {
        this.permissionRepository = permissionRepository;
        this.codePolicy = codePolicy;
        this.audit = audit;
    }

    /**
     * 注册权限码：格式校验 + 全域唯一，注册写平台级审计。
     *
     * @param request 注册请求
     * @return 权限码视图
     */
    public PermissionView register(PermissionRegisterRequest request) {
        // 先做格式与通配符校验
        codePolicy.validate(request.permissionCode());
        String code = request.permissionCode().trim();
        if (permissionRepository.existsByCode(code)) {
            throw new BizException(IamErrorCode.PERMISSION_CODE_DUPLICATE);
        }
        PermissionData data = new PermissionData();
        data.setPermissionCode(code);
        // 三段式拆解列 NOT NULL：domain/resource/action 由权限码解析写入
        String[] segments = code.split(":");
        data.setDomain(segments[0]);
        data.setResource(segments[1]);
        data.setAction(segments[2]);
        data.setDescription(request.description());
        data.setStatus("ENABLED");
        PermissionData created = permissionRepository.insert(data);
        // 平台表变更写平台级审计（tenant_id NULL）
        audit.writePlatformEvent("PERMISSION_CHANGE", null, null, "SUCCESS",
                "{\"action\":\"register\",\"code\":\"" + code + "\"}");
        return permissionRepository.toView(created);
    }

    /**
     * 查询全域权限码目录。
     *
     * @return 权限码视图列表
     */
    public List<PermissionView> list() {
        return permissionRepository.listViewsOrderByCode();
    }
}
