package com.snail.platform.iam.infrastructure.persistence.repository;

import com.snail.platform.iam.domain.repository.MenuRoleRepository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.iam.domain.model.MenuRoleData;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.menu.MenuRoleMapper;
import com.snail.platform.iam.infrastructure.persistence.po.menu.MenuRolePo;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;

/**
 * 角色-菜单授权持久化仓库：封装授权集合查询、引用计数与全量覆盖。
 */
@Repository
public class MenuRoleRepositoryImpl implements MenuRoleRepository {

    /** IAM 模块持久化入口。 */
    private final IamPersistence persistence;

    /**
     * 创建角色菜单仓库。
     *
     * @param persistence IAM 模块持久化入口
     */
    public MenuRoleRepositoryImpl(IamPersistence persistence) {
        this.persistence = persistence;
    }

    /**
     * 查询租户内角色已授权菜单 ID 集合。
     *
     * @param tenantId 租户 ID
     * @param roleId 角色 ID
     * @return 菜单 ID 集合
     */
    public Set<Long> findMenuIds(long tenantId, long roleId) {
        return persistence.mapper(MenuRoleMapper.class).selectList(new LambdaQueryWrapper<MenuRolePo>()
                        .eq(MenuRolePo::getTenantId, tenantId)
                        .eq(MenuRolePo::getRoleId, roleId))
                .stream().map(MenuRolePo::getMenuId).collect(Collectors.toSet());
    }

    /**
     * 统计引用指定菜单的角色授权数量。
     *
     * @param menuId 菜单 ID
     * @return 授权数量
     */
    public long countByMenu(long menuId) {
        Long count = persistence.mapper(MenuRoleMapper.class).selectCount(new LambdaQueryWrapper<MenuRolePo>()
                .eq(MenuRolePo::getMenuId, menuId));
        return count == null ? 0 : count;
    }

    /**
     * 全量覆盖角色菜单授权：先统计旧授权数，删除旧授权后按去重排序结果重插；返回被清空数量。
     *
     * @param tenantId 租户 ID
     * @param roleId 角色 ID
     * @param menuIds 目标菜单 ID 集合
     * @param granterId 授权人 ID
     * @param grantTime 授权时间
     * @return 覆盖前旧授权行数
     */
    public long replaceRoleMenus(long tenantId, long roleId, List<Long> menuIds, Long granterId, Instant grantTime) {
        MenuRoleMapper mapper = persistence.mapper(MenuRoleMapper.class);
        Long revoked = mapper.selectCount(new LambdaQueryWrapper<MenuRolePo>()
                .eq(MenuRolePo::getTenantId, tenantId)
                .eq(MenuRolePo::getRoleId, roleId));
        mapper.delete(new LambdaQueryWrapper<MenuRolePo>()
                .eq(MenuRolePo::getTenantId, tenantId)
                .eq(MenuRolePo::getRoleId, roleId));
        for (Long menuId : menuIds.stream().distinct().sorted().toList()) {
            MenuRoleData data = new MenuRoleData();
            data.setTenantId(tenantId);
            data.setRoleId(roleId);
            data.setMenuId(menuId);
            data.setGranterId(granterId == null ? 0L : granterId);
            data.setGrantTime(grantTime);
            MenuRolePo grant = new MenuRolePo();
            grant.setTenantId(data.getTenantId());
            grant.setRoleId(data.getRoleId());
            grant.setMenuId(data.getMenuId());
            grant.setGranterId(data.getGranterId());
            grant.setGrantTime(data.getGrantTime());
            mapper.insert(grant);
        }
        return revoked == null ? 0 : revoked;
    }
}
