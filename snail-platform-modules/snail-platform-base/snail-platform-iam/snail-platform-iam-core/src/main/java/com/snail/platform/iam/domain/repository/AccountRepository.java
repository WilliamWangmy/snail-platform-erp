package com.snail.platform.iam.domain.repository;

import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.iam.api.dto.account.AccountQuery;
import com.snail.platform.iam.api.dto.account.AccountView;
import com.snail.platform.iam.domain.model.AccountData;
import com.snail.platform.iam.domain.model.AccountTenantData;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * AccountRepository 领域仓库端口（实现位于基础设施持久层）。
 * 账号持久化仓库：封装账号主档、账号法人归属与凭据版本补充的查询/写入，向业务层返回领域数据与视图。
 */
public interface AccountRepository {

    public AccountData findById(long id);

    public AccountData findInTenant(long tenantId, long id);

    public AccountData findByTenantAndUsername(long tenantId, String username);

    public List<AccountData> listByUsername(String username);

    public List<AccountData> listByKeycloakSub(String keycloakSub);

    public boolean existsUsername(long tenantId, String username);

    public boolean existsEmployee(long tenantId, long employeeId);

    public AccountData insert(AccountData data);

    public boolean updateOptimistic(AccountData data, int expectedVersion);

    public int updateProfile(long tenantId, long id, int version, String displayName, String locale, String timeZone, Long updaterId, Instant updateTime);

    public int updateStatus(long tenantId, long id, int version, String status, Long updaterId, Instant updateTime);

    public int updateKeycloakSub(long tenantId, long id, int version, String keycloakSub, Long updaterId, Instant updateTime);

    public void insertTenantBinding(AccountTenantData data);

    public Long findPrimaryLegalEntityId(long tenantId, long accountId);

    /**
     * 乐观锁更新主法人绑定行的法人归属（HRM 调动事件联动）。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @param legalEntityId 目标法人 ID
     * @param updaterId 更新人 ID，可空
     * @param updateTime 更新时间
     * @return 影响行数；0 表示主绑定行不存在或版本冲突
     */
    public int updatePrimaryLegalEntity(long tenantId, long accountId, Long legalEntityId, Long updaterId,
                                        Instant updateTime);

    public PageResult<AccountView> page(long tenantId, AccountQuery query);

    public AccountView toView(AccountData data);

    public AccountView toPlainView(AccountData data);

}
