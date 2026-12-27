package com.snail.platform.iam.infrastructure.persistence.mapper.account;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountCredentialPo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 账号凭据数据访问；凭据更新必须走乐观锁 XML 方法，禁止无版本覆盖。
 */
@Mapper
public interface AccountCredentialMapper extends BaseMapper<AccountCredentialPo> {

    /**
     * 按租户与账号加锁查询当前有效凭据，供改密与失败计数串行化。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @return 凭据记录；不存在返回 null
     */
    AccountCredentialPo selectByAccountForUpdate(@Param("tenantId") long tenantId, @Param("accountId") long accountId);

    /**
     * 轮换凭据：覆盖密文/摘要/强改密标记/时间戳并递增版本。
     *
     * @param tenantId 租户 ID
     * @param id 凭据 ID
     * @param version 期望版本
     * @param cipher 新密文信封，可空（非密码凭据）
     * @param hash 新 HMAC 摘要，可空
     * @param keyVersion 密钥版本
     * @param mustChangePassword 强改密标记
     * @param forcedChangeReason 强改密原因，可空
     * @param passwordSetSource 密码来源
     * @param changedAt 改密时刻，可空
     * @param expiresAt 过期时刻，可空
     * @param updaterId 更新人
     * @param updateTime 更新时间
     * @return 影响行数；0 表示版本冲突
     */
    int rotate(@Param("tenantId") long tenantId,
               @Param("id") long id,
               @Param("version") int version,
               @Param("secretCipher") byte[] secretCipher,
               @Param("secretHash") String secretHash,
               @Param("keyVersion") Integer keyVersion,
               @Param("mustChangePassword") int mustChangePassword,
               @Param("forcedChangeReason") String forcedChangeReason,
               @Param("passwordSetSource") String passwordSetSource,
               @Param("passwordChangedAt") java.time.Instant passwordChangedAt,
               @Param("passwordExpiresAt") java.time.Instant passwordExpiresAt,
               @Param("updaterId") Long updaterId,
               @Param("updateTime") java.time.Instant updateTime);
}
