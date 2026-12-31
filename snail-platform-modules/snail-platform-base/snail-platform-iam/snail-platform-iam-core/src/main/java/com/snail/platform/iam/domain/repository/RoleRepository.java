package com.snail.platform.iam.domain.repository;

import com.snail.platform.iam.api.dto.role.RoleView;
import com.snail.platform.iam.domain.model.RoleData;
import java.util.Collection;
import java.util.List;

/**
 * RoleRepository 领域仓库端口（实现位于基础设施持久层）。
 * 角色持久化仓库：封装角色主档读写与 PO → 领域数据/视图转换。
 */
public interface RoleRepository {

    public RoleData findInTenant(long tenantId, long id);

    public RoleData findByTenantAndCode(long tenantId, String code);

    public boolean existsCode(long tenantId, String code);

    public RoleData insert(RoleData data);

    public boolean updateOptimistic(RoleData data, int expectedVersion);

    public List<RoleData> listByTenantOrderByCode(long tenantId);

    public List<RoleData> listEnabledByIds(long tenantId, Collection<Long> roleIds);

    public RoleView toView(RoleData data);

}
