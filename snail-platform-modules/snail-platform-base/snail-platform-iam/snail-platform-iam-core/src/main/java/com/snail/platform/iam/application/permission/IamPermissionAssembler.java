package com.snail.platform.iam.application.permission;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.iam.config.IamProperties;
import com.snail.platform.iam.domain.PermissionCodePolicy;
import com.snail.platform.iam.infrastructure.persistence.mapper.permission.PermissionMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.role.AccountRoleMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.role.RoleMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.role.RolePermissionMapper;
import com.snail.platform.iam.infrastructure.persistence.po.permission.PermissionPo;
import com.snail.platform.iam.infrastructure.persistence.po.role.AccountRolePo;
import com.snail.platform.iam.infrastructure.persistence.po.role.RolePo;
import com.snail.platform.iam.infrastructure.persistence.po.role.RolePermissionPo;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;

/**
 * 权限组装器：账号 → 有效角色授权 → 启用角色 → 角色权限码 → 启用权限码，
 * 去重排序后按上限校验（详细设计 §6.6）。零在线权限查询跳数——本类仅供
 * 登录回调对账与令牌声明组装使用，不在业务请求关键路径上调用。
 */
@Component
public class IamPermissionAssembler {

    /** 模块级 Mapper 获取入口，所有 Mapper 经 IAM 专属 SqlSessionTemplate 代理访问。 */
    private final IamPersistence persistence;

    /** 权限码策略。 */
    private final PermissionCodePolicy codePolicy;
    /** IAM 配置（上限）。 */
    private final IamProperties properties;

    /**
     * 创建权限组装器。
     *
     * @param codePolicy 权限码策略
     * @param properties IAM 配置
     * @param persistence 模块级 Mapper 获取入口
     */
    public IamPermissionAssembler(IamPersistence persistence,
                        PermissionCodePolicy codePolicy,
                        IamProperties properties) {
        this.persistence = persistence;
                        this.codePolicy = codePolicy;
        this.properties = properties;
    }

    /**
     * 获取角色 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return RoleMapper 代理
     */
    private RoleMapper roleMapper() {
        return persistence.mapper(RoleMapper.class);
    }

    /**
     * 获取账号角色 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return AccountRoleMapper 代理
     */
    private AccountRoleMapper accountRoleMapper() {
        return persistence.mapper(AccountRoleMapper.class);
    }

    /**
     * 获取角色权限 Mapper 代理，随调用绑定当前 IAM 模块事务。
     *
     * @return RolePermissionMapper 代理
     */
    private RolePermissionMapper rolePermissionMapper() {
        return persistence.mapper(RolePermissionMapper.class);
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
     * 组装账号当前生效权限码集合（去重升序、上限校验）。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @param now 当前时刻（有效期覆盖判定）
     * @return 生效权限码列表；无授权返回空列表
     * @throws BizException 超出令牌上限时抛出 IAM_PERMISSION_BUDGET_EXCEEDED
     */
    public List<String> assemble(long tenantId, long accountId, Instant now) {
        // 1) 账号 → 状态 ACTIVE 且有效期覆盖当前时刻的角色授权
        LambdaQueryWrapper<AccountRolePo> grantQuery = new LambdaQueryWrapper<AccountRolePo>()
                .eq(AccountRolePo::getTenantId, tenantId)
                .eq(AccountRolePo::getAccountId, accountId)
                .eq(AccountRolePo::getStatus, "ACTIVE")
                .and(w -> w.isNull(AccountRolePo::getValidTo).or().gt(AccountRolePo::getValidTo, now))
                .and(w -> w.isNull(AccountRolePo::getValidFrom).or().le(AccountRolePo::getValidFrom, now));
        List<AccountRolePo> grants = accountRoleMapper().selectList(grantQuery);
        if (grants.isEmpty()) {
            return List.of();
        }
        // 2) 授权 → 启用角色（DISABLED 角色不参与组装）
        Set<Long> roleIds = new HashSet<>();
        for (AccountRolePo grant : grants) {
            roleIds.add(grant.getRoleId());
        }
        LambdaQueryWrapper<RolePo> roleQuery = new LambdaQueryWrapper<RolePo>()
                .eq(RolePo::getTenantId, tenantId)
                .eq(RolePo::getStatus, "ENABLED")
                .in(RolePo::getId, roleIds);
        List<RolePo> roles = roleMapper().selectList(roleQuery);
        if (roles.isEmpty()) {
            return List.of();
        }
        // 3) 角色 → 角色权限码
        Set<String> codeSet = new HashSet<>();
        for (RolePo role : roles) {
            LambdaQueryWrapper<RolePermissionPo> rpQuery = new LambdaQueryWrapper<RolePermissionPo>()
                    .eq(RolePermissionPo::getTenantId, tenantId)
                    .eq(RolePermissionPo::getRoleId, role.getId());
            for (RolePermissionPo rp : rolePermissionMapper().selectList(rpQuery)) {
                codeSet.add(rp.getPermissionCode());
            }
        }
        if (codeSet.isEmpty()) {
            return List.of();
        }
        // 4) 权限码 → 仅保留 ENABLED 状态的注册码
        LambdaQueryWrapper<PermissionPo> permQuery = new LambdaQueryWrapper<PermissionPo>()
                .eq(PermissionPo::getStatus, "ENABLED")
                .in(PermissionPo::getPermissionCode, codeSet);
        Set<String> enabled = new HashSet<>();
        for (PermissionPo perm : permissionMapper().selectList(permQuery)) {
            enabled.add(perm.getPermissionCode());
        }
        // 5) 去重排序 + 上限校验（超限拒绝签发，不静默截断）
        return codePolicy.assembleTokenPermissions(enabled, properties.getPermission().getMaxPermissionsPerToken());
    }

    /**
     * 校验权限码集合全部存在于全域目录且为启用状态；供角色授权覆盖前校验。
     *
     * @param codes 权限码集合
     * @throws BizException 含未注册或停用码时抛出 IAM_PERMISSION_CODE_INVALID
     */
    public void requireAllRegistered(java.util.Collection<String> codes) {
        if (codes == null || codes.isEmpty()) {
            return;
        }
        LambdaQueryWrapper<PermissionPo> query = new LambdaQueryWrapper<PermissionPo>()
                .eq(PermissionPo::getStatus, "ENABLED")
                .in(PermissionPo::getPermissionCode, codes);
        List<String> registered = permissionMapper().selectList(query).stream()
                .map(PermissionPo::getPermissionCode)
                .toList();
        if (registered.size() != new HashSet<>(codes).size()) {
            throw new BizException(IamErrorCode.PERMISSION_CODE_INVALID);
        }
    }
}
