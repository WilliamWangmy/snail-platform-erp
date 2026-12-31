package com.snail.platform.iam.infrastructure.persistence.repository;

import com.snail.platform.iam.domain.repository.CredentialRepository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.snail.platform.iam.api.enums.CredentialType;
import com.snail.platform.iam.domain.model.AccountCredentialData;
import com.snail.platform.iam.domain.model.PasswordHistoryData;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.AccountCredentialMapper;
import com.snail.platform.iam.infrastructure.persistence.mapper.account.PasswordHistoryMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountCredentialPo;
import com.snail.platform.iam.infrastructure.persistence.po.account.PasswordHistoryPo;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;

/**
 * 账号凭证与密码历史持久化仓库：封装凭据查询、乐观锁轮换、失败计数清零与历史哈希读取。
 */
@Repository
public class CredentialRepositoryImpl implements CredentialRepository {

    /** IAM 模块持久化入口。 */
    private final IamPersistence persistence;

    /**
     * 创建凭证仓库。
     *
     * @param persistence IAM 模块持久化入口
     */
    public CredentialRepositoryImpl(IamPersistence persistence) {
        this.persistence = persistence;
    }

    /**
     * 查询账号 PASSWORD 凭据。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @return 凭据数据；不存在返回 null
     */
    public AccountCredentialData findPassword(long tenantId, long accountId) {
        return toData(persistence.mapper(AccountCredentialMapper.class).selectOne(
                new LambdaQueryWrapper<AccountCredentialPo>()
                        .eq(AccountCredentialPo::getTenantId, tenantId)
                        .eq(AccountCredentialPo::getAccountId, accountId)
                        .eq(AccountCredentialPo::getCredentialType, CredentialType.PASSWORD.name())));
    }

    /**
     * 按账号加行锁查询凭据（不按凭据类型过滤），须在事务内调用。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @return 凭据数据；不存在返回 null
     */
    public AccountCredentialData findForUpdate(long tenantId, long accountId) {
        return toData(persistence.mapper(AccountCredentialMapper.class).selectByAccountForUpdate(tenantId, accountId));
    }

    /**
     * 插入 PASSWORD 凭据并回填主键。
     *
     * @param data 凭据数据
     * @return 带主键的凭据数据
     */
    public AccountCredentialData insert(AccountCredentialData data) {
        AccountCredentialPo po = new AccountCredentialPo();
        po.setTenantId(data.getTenantId());
        po.setAccountId(data.getAccountId());
        po.setCredentialType(data.getCredentialType());
        po.setStatus(data.getStatus());
        po.setSecretCipher(data.getSecretCipher());
        po.setSecretHash(data.getSecretHash());
        po.setKeyVersion(data.getKeyVersion());
        po.setMustChangePassword(data.getMustChangePassword());
        po.setForcedChangeReason(data.getForcedChangeReason());
        po.setPasswordSetSource(data.getPasswordSetSource());
        po.setPasswordChangedAt(data.getPasswordChangedAt());
        po.setPasswordExpiresAt(data.getPasswordExpiresAt());
        po.setFailedAttempts(data.getFailedAttempts());
        po.setLockedUntil(data.getLockedUntil());
        po.setCreatorId(data.getCreatorId());
        po.setCreatorName(data.getCreatorName());
        po.setCreateTime(data.getCreateTime());
        po.setUpdaterId(data.getUpdaterId());
        po.setUpdateTime(data.getUpdateTime());
        po.setVersion(data.getVersion());
        persistence.mapper(AccountCredentialMapper.class).insert(po);
        return toData(po);
    }

    /**
     * 按主键整行更新凭据（失败计数/锁定时间记录使用）。
     *
     * @param data 凭据数据
     */
    public void updateById(AccountCredentialData data) {
        AccountCredentialPo po = toPo(data);
        persistence.mapper(AccountCredentialMapper.class).updateById(po);
    }

    /**
     * 乐观锁轮换密码：写入密文/哈希、清空失败计数与锁定并递增版本。
     *
     * @param tenantId 租户 ID
     * @param id 凭据 ID
     * @param version 期望版本
     * @param secretCipher 新密文，可为空（仅置强制改密）
     * @param secretHash 新哈希，可为空
     * @param keyVersion 密钥版本
     * @param mustChangePassword 是否强制改密（1/0）
     * @param forcedChangeReason 强制改密原因
     * @param passwordSetSource 密码设置来源
     * @param passwordChangedAt 密码变更时间
     * @param passwordExpiresAt 密码过期时间
     * @param updaterId 更新人 ID
     * @param updateTime 更新时间
     * @return 影响行数
     */
    public int rotate(long tenantId, long id, int version, byte[] secretCipher, String secretHash,
                      Integer keyVersion, int mustChangePassword, String forcedChangeReason,
                      String passwordSetSource, Instant passwordChangedAt, Instant passwordExpiresAt,
                      Long updaterId, Instant updateTime) {
        return persistence.mapper(AccountCredentialMapper.class).rotate(tenantId, id, version, secretCipher,
                secretHash, keyVersion, mustChangePassword, forcedChangeReason, passwordSetSource,
                passwordChangedAt, passwordExpiresAt, updaterId, updateTime);
    }

    /**
     * 清零账号凭据失败计数并释放锁定。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @param now 更新时间
     */
    public void clearFailureState(long tenantId, long accountId, Instant now) {
        persistence.mapper(AccountCredentialMapper.class).update(null, new LambdaUpdateWrapper<AccountCredentialPo>()
                .eq(AccountCredentialPo::getTenantId, tenantId)
                .eq(AccountCredentialPo::getAccountId, accountId)
                .set(AccountCredentialPo::getFailedAttempts, 0)
                .set(AccountCredentialPo::getLockedUntil, null)
                .set(AccountCredentialPo::getUpdateTime, now));
    }

    /**
     * 查询账号 PASSWORD 凭据版本；无凭据返回 null。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @return 凭据版本，可空
     */
    public Integer passwordCredentialVersion(long tenantId, long accountId) {
        AccountCredentialPo credential = persistence.mapper(AccountCredentialMapper.class).selectOne(
                new LambdaQueryWrapper<AccountCredentialPo>()
                        .select(AccountCredentialPo::getVersion)
                        .eq(AccountCredentialPo::getTenantId, tenantId)
                        .eq(AccountCredentialPo::getAccountId, accountId)
                        .eq(AccountCredentialPo::getCredentialType, CredentialType.PASSWORD.name()));
        return credential == null || credential.getVersion() == null ? null : credential.getVersion();
    }

    /**
     * 批量查询账号 PASSWORD 凭据版本，账号 ID → 版本。
     *
     * @param tenantId 租户 ID
     * @param accountIds 账号 ID 集合
     * @return 账号 ID 到凭据版本的映射
     */
    public Map<Long, Integer> passwordCredentialVersions(long tenantId, Collection<Long> accountIds) {
        return persistence.mapper(AccountCredentialMapper.class).selectList(
                        new LambdaQueryWrapper<AccountCredentialPo>()
                                .select(AccountCredentialPo::getAccountId, AccountCredentialPo::getVersion)
                                .eq(AccountCredentialPo::getTenantId, tenantId)
                                .in(AccountCredentialPo::getAccountId, accountIds)
                                .eq(AccountCredentialPo::getCredentialType, CredentialType.PASSWORD.name()))
                .stream()
                .filter(c -> c.getVersion() != null)
                .collect(Collectors.toMap(AccountCredentialPo::getAccountId,
                        AccountCredentialPo::getVersion, (left, right) -> left));
    }

    /**
     * 插入密码历史。
     *
     * @param data 密码历史数据
     */
    public void insertHistory(PasswordHistoryData data) {
        PasswordHistoryPo po = new PasswordHistoryPo();
        po.setTenantId(data.getTenantId());
        po.setAccountId(data.getAccountId());
        po.setCredentialId(data.getCredentialId());
        po.setSecretHash(data.getSecretHash());
        po.setKeyVersion(data.getKeyVersion());
        po.setChangeSource(data.getChangeSource());
        po.setChangedAt(data.getChangedAt());
        po.setCreateTime(data.getCreateTime());
        po.setCreatorId(data.getCreatorId());
        po.setCreatorName(data.getCreatorName());
        persistence.mapper(PasswordHistoryMapper.class).insert(po);
    }

    /**
     * 查询账号最近 N 条密码历史哈希，按主键倒序。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @param limit 数量上限
     * @return 历史哈希列表
     */
    public List<String> recentHashes(long tenantId, long accountId, int limit) {
        return persistence.mapper(PasswordHistoryMapper.class).selectRecentHashes(tenantId, accountId, limit);
    }

    private static AccountCredentialData toData(AccountCredentialPo po) {
        if (po == null) {
            return null;
        }
        AccountCredentialData data = new AccountCredentialData();
        data.setId(po.getId());
        data.setTenantId(po.getTenantId());
        data.setAccountId(po.getAccountId());
        data.setCredentialType(po.getCredentialType());
        data.setStatus(po.getStatus());
        data.setSecretCipher(po.getSecretCipher());
        data.setSecretHash(po.getSecretHash());
        data.setKeyVersion(po.getKeyVersion());
        data.setMustChangePassword(po.getMustChangePassword());
        data.setForcedChangeReason(po.getForcedChangeReason());
        data.setPasswordSetSource(po.getPasswordSetSource());
        data.setPasswordChangedAt(po.getPasswordChangedAt());
        data.setPasswordExpiresAt(po.getPasswordExpiresAt());
        data.setFailedAttempts(po.getFailedAttempts());
        data.setLockedUntil(po.getLockedUntil());
        data.setCreatorId(po.getCreatorId());
        data.setCreatorName(po.getCreatorName());
        data.setCreateTime(po.getCreateTime());
        data.setUpdaterId(po.getUpdaterId());
        data.setUpdateTime(po.getUpdateTime());
        data.setVersion(po.getVersion());
        return data;
    }

    private static AccountCredentialPo toPo(AccountCredentialData data) {
        AccountCredentialPo po = new AccountCredentialPo();
        po.setId(data.getId());
        po.setTenantId(data.getTenantId());
        po.setAccountId(data.getAccountId());
        po.setCredentialType(data.getCredentialType());
        po.setStatus(data.getStatus());
        po.setSecretCipher(data.getSecretCipher());
        po.setSecretHash(data.getSecretHash());
        po.setKeyVersion(data.getKeyVersion());
        po.setMustChangePassword(data.getMustChangePassword());
        po.setForcedChangeReason(data.getForcedChangeReason());
        po.setPasswordSetSource(data.getPasswordSetSource());
        po.setPasswordChangedAt(data.getPasswordChangedAt());
        po.setPasswordExpiresAt(data.getPasswordExpiresAt());
        po.setFailedAttempts(data.getFailedAttempts());
        po.setLockedUntil(data.getLockedUntil());
        po.setCreatorId(data.getCreatorId());
        po.setCreatorName(data.getCreatorName());
        po.setCreateTime(data.getCreateTime());
        po.setUpdaterId(data.getUpdaterId());
        po.setUpdateTime(data.getUpdateTime());
        po.setVersion(data.getVersion());
        return po;
    }
}
