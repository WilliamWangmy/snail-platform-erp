package com.snail.platform.iam.domain.repository;

import com.snail.platform.iam.domain.model.AccountRoleData;
import java.time.Instant;
import java.util.List;

/**
 * AccountRoleRepository 领域仓库端口（实现位于基础设施持久层）。
 * 账号-角色授权持久化仓库：封装有效授权查询、受影响账号反查与全量覆盖。
 */
public interface AccountRoleRepository {

    public List<Long> accountIdsByRole(long tenantId, long roleId);

    public List<AccountRoleData> listActiveGrants(long tenantId, long accountId, Instant now);

    public void replaceAccountRoles(long tenantId, long accountId, List<Long> roleIds);

    public List<Long> roleIdsByAccount(long tenantId, long accountId);

}
