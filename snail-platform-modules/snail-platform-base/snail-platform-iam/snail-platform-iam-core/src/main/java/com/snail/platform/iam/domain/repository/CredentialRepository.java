package com.snail.platform.iam.domain.repository;

import com.snail.platform.iam.api.enums.CredentialType;
import com.snail.platform.iam.domain.model.AccountCredentialData;
import com.snail.platform.iam.domain.model.PasswordHistoryData;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * CredentialRepository 领域仓库端口（实现位于基础设施持久层）。
 * 账号凭证与密码历史持久化仓库：封装凭据查询、乐观锁轮换、失败计数清零与历史哈希读取。
 */
public interface CredentialRepository {

    public AccountCredentialData findPassword(long tenantId, long accountId);

    public AccountCredentialData findForUpdate(long tenantId, long accountId);

    public AccountCredentialData insert(AccountCredentialData data);

    public void updateById(AccountCredentialData data);

    public int rotate(long tenantId, long id, int version, byte[] secretCipher, String secretHash, Integer keyVersion, int mustChangePassword, String forcedChangeReason, String passwordSetSource, Instant passwordChangedAt, Instant passwordExpiresAt, Long updaterId, Instant updateTime);

    public void clearFailureState(long tenantId, long accountId, Instant now);

    public Integer passwordCredentialVersion(long tenantId, long accountId);

    public Map<Long, Integer> passwordCredentialVersions(long tenantId, Collection<Long> accountIds);

    public void insertHistory(PasswordHistoryData data);

    public List<String> recentHashes(long tenantId, long accountId, int limit);

}
