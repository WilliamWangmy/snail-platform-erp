package com.snail.platform.iam.domain.repository;

import com.snail.platform.iam.domain.model.MenuRoleData;
import java.time.Instant;
import java.util.List;
import java.util.Set;

/**
 * MenuRoleRepository 领域仓库端口（实现位于基础设施持久层）。
 * 角色-菜单授权持久化仓库：封装授权集合查询、引用计数与全量覆盖。
 */
public interface MenuRoleRepository {

    public Set<Long> findMenuIds(long tenantId, long roleId);

    public long countByMenu(long menuId);

    public long replaceRoleMenus(long tenantId, long roleId, List<Long> menuIds, Long granterId, Instant grantTime);

}
