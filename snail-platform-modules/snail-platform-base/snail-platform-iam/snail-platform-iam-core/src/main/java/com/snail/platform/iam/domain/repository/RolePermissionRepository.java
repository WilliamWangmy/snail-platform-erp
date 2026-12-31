package com.snail.platform.iam.domain.repository;

import java.util.List;

/**
 * RolePermissionRepository 领域仓库端口（实现位于基础设施持久层）。
 * 角色-权限授权持久化仓库：封装角色权限码查询与全量覆盖（先清空后重插）。
 */
public interface RolePermissionRepository {

    public List<String> findCodes(long tenantId, long roleId);

    public void replacePermissions(long tenantId, long roleId, List<String> permissionCodes);

}
