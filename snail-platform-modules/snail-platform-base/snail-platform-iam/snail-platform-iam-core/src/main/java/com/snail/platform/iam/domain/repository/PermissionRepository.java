package com.snail.platform.iam.domain.repository;

import com.snail.platform.iam.api.dto.permission.PermissionView;
import com.snail.platform.iam.domain.model.PermissionData;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * PermissionRepository 领域仓库端口（实现位于基础设施持久层）。
 * 权限码目录持久化仓库：封装权限码注册、目录查询与启用权限码集合查询。
 */
public interface PermissionRepository {

    public boolean existsByCode(String permissionCode);

    public PermissionData insert(PermissionData data);

    public List<PermissionView> listViewsOrderByCode();

    public Set<String> listAllCodes();

    public Set<String> listEnabledCodes();

    public Set<String> listEnabledCodesIn(Collection<String> codes);

    public PermissionView toView(PermissionData data);

}
