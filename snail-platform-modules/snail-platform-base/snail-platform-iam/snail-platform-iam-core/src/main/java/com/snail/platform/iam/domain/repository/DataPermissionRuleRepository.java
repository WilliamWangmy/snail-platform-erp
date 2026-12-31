package com.snail.platform.iam.domain.repository;

import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.security.data.DataPermissionDecision;
import com.snail.platform.iam.api.dto.datarule.DataRuleView;
import com.snail.platform.iam.domain.DataScopeResolver;
import com.snail.platform.iam.domain.model.DataPermissionRuleData;
import java.util.Collection;
import java.util.List;

/**
 * DataPermissionRuleRepository 领域仓库端口（实现位于基础设施持久层）。
 * 数据权限规则持久化仓库：封装规则读写、租户域存在性判断，并在仓库内完成规则 PO 向范围裁决器的桥接。
 */
public interface DataPermissionRuleRepository {

    public DataPermissionRuleData findInTenant(long tenantId, long id);

    public boolean existsDomain(long tenantId, String domain);

    public List<DataPermissionRuleData> listEnabledByPrincipal(long tenantId, String domain, String principalType, long principalId);

    public List<DataPermissionRuleData> listEnabledByRoles(long tenantId, String domain, Collection<Long> roleIds);

    public DataPermissionRuleData insert(DataPermissionRuleData data);

    public boolean updateOptimistic(DataPermissionRuleData data, int expectedVersion);

    public PageResult<DataRuleView> page(long tenantId, int page, int size, String domain);

    public DataPermissionDecision resolve(DataScopeResolver resolver, List<DataPermissionRuleData> rules, long accountId);

    public DataRuleView toView(DataPermissionRuleData data);

}
