package com.snail.platform.iam.application.permission;

import com.snail.platform.iam.api.error.IamErrorCode;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.iam.config.IamProperties;
import com.snail.platform.iam.domain.PermissionCodePolicy;
import com.snail.platform.iam.domain.model.AccountRoleData;
import com.snail.platform.iam.domain.model.RoleData;
import com.snail.platform.iam.domain.repository.AccountRoleRepository;
import com.snail.platform.iam.domain.repository.PermissionRepository;
import com.snail.platform.iam.domain.repository.RolePermissionRepository;
import com.snail.platform.iam.domain.repository.RoleRepository;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 权限组装器：账号 → 有效角色授权 → 启用角色 → 角色权限码 → 启用权限码，
 * 去重排序后按上限校验（详细设计 §6.6）。零在线权限查询跳数——本类仅供
 * 登录回调对账与令牌声明组装使用，不在业务请求关键路径上调用。
 */
@Component
public class IamPermissionAssembler {

    /** 账号角色授权仓库。 */
    private final AccountRoleRepository accountRoleRepository;
    /** 角色仓库。 */
    private final RoleRepository roleRepository;
    /** 角色权限仓库。 */
    private final RolePermissionRepository rolePermissionRepository;
    /** 权限码仓库。 */
    private final PermissionRepository permissionRepository;

    /** 权限码策略。 */
    private final PermissionCodePolicy codePolicy;
    /** IAM 配置（上限）。 */
    private final IamProperties properties;

    /**
     * 创建权限组装器。
     *
     * @param accountRoleRepository 账号角色授权仓库
     * @param roleRepository 角色仓库
     * @param rolePermissionRepository 角色权限仓库
     * @param permissionRepository 权限码仓库
     * @param codePolicy 权限码策略
     * @param properties IAM 配置
     */
    public IamPermissionAssembler(AccountRoleRepository accountRoleRepository,
                        RoleRepository roleRepository,
                        RolePermissionRepository rolePermissionRepository,
                        PermissionRepository permissionRepository,
                        PermissionCodePolicy codePolicy,
                        IamProperties properties) {
        this.accountRoleRepository = accountRoleRepository;
        this.roleRepository = roleRepository;
        this.rolePermissionRepository = rolePermissionRepository;
        this.permissionRepository = permissionRepository;
        this.codePolicy = codePolicy;
        this.properties = properties;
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
        List<AccountRoleData> grants = accountRoleRepository.listActiveGrants(tenantId, accountId, now);
        if (grants.isEmpty()) {
            return List.of();
        }
        // 2) 授权 → 启用角色（DISABLED 角色不参与组装）
        Set<Long> roleIds = new HashSet<>();
        for (AccountRoleData grant : grants) {
            roleIds.add(grant.getRoleId());
        }
        List<RoleData> roles = roleRepository.listEnabledByIds(tenantId, roleIds);
        if (roles.isEmpty()) {
            return List.of();
        }
        // 3) 角色 → 角色权限码
        Set<String> codeSet = new HashSet<>();
        for (RoleData role : roles) {
            codeSet.addAll(rolePermissionRepository.findCodes(tenantId, role.getId()));
        }
        if (codeSet.isEmpty()) {
            return List.of();
        }
        // 4) 权限码 → 仅保留 ENABLED 状态的注册码
        Set<String> enabled = new HashSet<>(permissionRepository.listEnabledCodesIn(codeSet));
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
        Set<String> registered = permissionRepository.listEnabledCodesIn(codes);
        if (registered.size() != new HashSet<>(codes).size()) {
            throw new BizException(IamErrorCode.PERMISSION_CODE_INVALID);
        }
    }
}
