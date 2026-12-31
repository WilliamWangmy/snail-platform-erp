package com.snail.platform.iam.infrastructure.persistence.repository;

import com.snail.platform.iam.domain.repository.RolePermissionRepository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.role.RolePermissionMapper;
import com.snail.platform.iam.infrastructure.persistence.po.role.RolePermissionPo;
import java.util.List;
import org.springframework.stereotype.Repository;

/**
 * 角色-权限授权持久化仓库：封装角色权限码查询与全量覆盖（先清空后重插）。
 */
@Repository
public class RolePermissionRepositoryImpl implements RolePermissionRepository {

    /** IAM 模块持久化入口。 */
    private final IamPersistence persistence;

    /**
     * 创建角色权限仓库。
     *
     * @param persistence IAM 模块持久化入口
     */
    public RolePermissionRepositoryImpl(IamPersistence persistence) {
        this.persistence = persistence;
    }

    /**
     * 查询角色已授权权限码：按权限码升序去重。
     *
     * @param tenantId 租户 ID
     * @param roleId 角色 ID
     * @return 权限码列表
     */
    public List<String> findCodes(long tenantId, long roleId) {
        return persistence.mapper(RolePermissionMapper.class).selectList(new LambdaQueryWrapper<RolePermissionPo>()
                        .eq(RolePermissionPo::getTenantId, tenantId)
                        .eq(RolePermissionPo::getRoleId, roleId)
                        .orderByAsc(RolePermissionPo::getPermissionCode))
                .stream()
                .map(RolePermissionPo::getPermissionCode)
                .distinct()
                .sorted()
                .toList();
    }

    /**
     * 全量覆盖角色权限码：物理删除旧授权后按去重排序结果逐条重插。
     *
     * @param tenantId 租户 ID
     * @param roleId 角色 ID
     * @param permissionCodes 目标权限码集合
     */
    public void replacePermissions(long tenantId, long roleId, List<String> permissionCodes) {
        RolePermissionMapper mapper = persistence.mapper(RolePermissionMapper.class);
        mapper.deleteByRole(tenantId, roleId);
        for (String code : permissionCodes.stream().distinct().sorted().toList()) {
            RolePermissionPo rp = new RolePermissionPo();
            rp.setTenantId(tenantId);
            rp.setRoleId(roleId);
            rp.setPermissionCode(code);
            mapper.insert(rp);
        }
    }
}
