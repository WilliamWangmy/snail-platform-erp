package com.snail.platform.iam.application.permission;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.iam.api.dto.permission.PermissionRegisterRequest;
import com.snail.platform.iam.api.dto.permission.PermissionView;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.iam.application.audit.IamAuditWriter;
import com.snail.platform.iam.domain.PermissionCodePolicy;
import com.snail.platform.iam.infrastructure.convert.PermissionConverter;
import com.snail.platform.iam.infrastructure.persistence.mapper.permission.PermissionMapper;
import com.snail.platform.iam.infrastructure.persistence.po.permission.PermissionPo;
import java.util.List;
import org.springframework.stereotype.Component;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;

/**
 * 权限码注册中心应用服务：全域权限码注册与启停；码创建后不可改（详细设计 §7.2）。
 */
@Component
public class PermissionApplicationService {

    /** 模块级 Mapper 获取入口，所有 Mapper 经 IAM 专属 SqlSessionTemplate 代理访问。 */
    private final IamPersistence persistence;

    /** 权限码策略。 */
    private final PermissionCodePolicy codePolicy;
    /** 审计写入器（平台级审计）。 */
    private final IamAuditWriter audit;
    /** 权限码 PO → 视图映射器。 */
    private final PermissionConverter permissionConverter;

    /**
     * 创建权限码应用服务。
     *
     * @param codePolicy 权限码策略
     * @param audit 审计写入器
     * @param permissionConverter 权限码映射器
     * @param persistence 模块级 Mapper 获取入口
     */
    public PermissionApplicationService(IamPersistence persistence,
                        PermissionCodePolicy codePolicy,
                        IamAuditWriter audit,
                        PermissionConverter permissionConverter) {
        this.persistence = persistence;
        this.codePolicy = codePolicy;
        this.audit = audit;
        this.permissionConverter = permissionConverter;
    }

    /**
     * 获取权限 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return PermissionMapper 代理
     */
    private PermissionMapper permissionMapper() {
        return persistence.mapper(PermissionMapper.class);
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
        Long count = permissionMapper().selectCount(new LambdaQueryWrapper<PermissionPo>()
                .eq(PermissionPo::getPermissionCode, code));
        if (count != null && count > 0) {
            throw new BizException(IamErrorCode.PERMISSION_CODE_DUPLICATE);
        }
        PermissionPo po = new PermissionPo();
        po.setPermissionCode(code);
        // 三段式拆解列 NOT NULL：domain/resource/action 由权限码解析写入
        String[] segments = code.split(":");
        po.setDomain(segments[0]);
        po.setResource(segments[1]);
        po.setAction(segments[2]);
        po.setDescription(request.description());
        po.setStatus("ENABLED");
        permissionMapper().insert(po);
        // 平台表变更写平台级审计（tenant_id NULL）
        audit.writePlatformEvent("PERMISSION_CHANGE", null, null, "SUCCESS",
                "{\"action\":\"register\",\"code\":\"" + code + "\"}");
        return permissionConverter.toView(po);
    }

    /**
     * 查询全域权限码目录。
     *
     * @return 权限码视图列表
     */
    public List<PermissionView> list() {
        return permissionMapper().selectList(new LambdaQueryWrapper<PermissionPo>()
                .orderByAsc(PermissionPo::getPermissionCode)).stream().map(permissionConverter::toView).toList();
    }
}
