package com.snail.platform.iam.domain.repository;

import com.snail.platform.iam.api.dto.sso.AccountIdentityView;
import java.util.List;

/**
 * AccountIdentityRepository 领域仓库端口（实现位于基础设施持久层）。
 * 账号外部身份绑定持久化仓库：按租户与账号查询绑定列表并映射为只读视图。
 */
public interface AccountIdentityRepository {

    public List<AccountIdentityView> listByAccount(long tenantId, long accountId);

}
