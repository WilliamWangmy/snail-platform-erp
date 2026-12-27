package com.snail.platform.iam.infrastructure.persistence.po.account;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;

/**
 * 账号凭据持久化对象，对应 iam_account_credential；日志型表只追加、无逻辑删除与乐观锁。
 *
 * <p>secret_cipher 与 secret_hash 必须成对出现或同时为空（CHECK 约束保证），
 * must_change_password 与 forced_change_reason 严格成对。</p>
 */
@TableName("iam_account_credential")
public class AccountCredentialPo {

    /** 主键，数据库自增。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 租户 ID。 */
    private Long tenantId;

    /** 账号 ID。 */
    private Long accountId;

    /** 凭据类型（PASSWORD/TOTP/EXTERNAL）。 */
    private String credentialType;

    /** 凭据状态（ACTIVE/EXPIRED/REVOKED）。 */
    private String status;

    /** 密文信封（格式版本 + key_version + IV + AES-GCM 密文），禁止明文落库。 */
    private byte[] secretCipher;

    /** HMAC-SHA256 摘要（CHAR(64) ascii），与密文成对出现。 */
    private String secretHash;

    /** 密钥版本，与 Vault 轮换记录对应。 */
    private Integer keyVersion;

    /** 是否强制下次登录改密：1=是，0=否。 */
    private Integer mustChangePassword;

    /** 强制改密原因（FIRST_LOGIN/ADMIN_RESET/POLICY_EXPIRED/COMPROMISED），未强制时为空。 */
    private String forcedChangeReason;

    /** 当前密码设置来源（INITIAL/ADMIN_RESET/USER）。 */
    private String passwordSetSource;

    /** 上次改密时刻，UTC，可空。 */
    private Instant passwordChangedAt;

    /** 密码过期时刻，UTC，可空。 */
    private Instant passwordExpiresAt;

    /** 连续认证失败次数。 */
    private Integer failedAttempts;

    /** 锁定截止时刻，UTC，可空。 */
    private Instant lockedUntil;

    /** 创建人 ID，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private Long creatorId;

    /** 创建人姓名快照，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private String creatorName;

    /** 创建时间（UTC），由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private Instant createTime;

    /** 最后更新人 ID，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updaterId;

    /** 最后更新时间（UTC），由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Instant updateTime;

    /** 乐观锁版本号，与 DDL version 列对应，轮换语句作 WHERE 条件。 */
    private Integer version;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public void setTenantId(Long tenantId) {
        this.tenantId = tenantId;
    }

    public Long getAccountId() {
        return accountId;
    }

    public void setAccountId(Long accountId) {
        this.accountId = accountId;
    }

    public String getCredentialType() {
        return credentialType;
    }

    public void setCredentialType(String credentialType) {
        this.credentialType = credentialType;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public byte[] getSecretCipher() {
        return secretCipher;
    }

    public void setSecretCipher(byte[] secretCipher) {
        this.secretCipher = secretCipher;
    }

    public String getSecretHash() {
        return secretHash;
    }

    public void setSecretHash(String secretHash) {
        this.secretHash = secretHash;
    }

    public Integer getKeyVersion() {
        return keyVersion;
    }

    public void setKeyVersion(Integer keyVersion) {
        this.keyVersion = keyVersion;
    }

    public Integer getMustChangePassword() {
        return mustChangePassword;
    }

    public void setMustChangePassword(Integer mustChangePassword) {
        this.mustChangePassword = mustChangePassword;
    }

    public String getForcedChangeReason() {
        return forcedChangeReason;
    }

    public void setForcedChangeReason(String forcedChangeReason) {
        this.forcedChangeReason = forcedChangeReason;
    }

    public String getPasswordSetSource() {
        return passwordSetSource;
    }

    public void setPasswordSetSource(String passwordSetSource) {
        this.passwordSetSource = passwordSetSource;
    }

    public Instant getPasswordChangedAt() {
        return passwordChangedAt;
    }

    public void setPasswordChangedAt(Instant passwordChangedAt) {
        this.passwordChangedAt = passwordChangedAt;
    }

    public Instant getPasswordExpiresAt() {
        return passwordExpiresAt;
    }

    public void setPasswordExpiresAt(Instant passwordExpiresAt) {
        this.passwordExpiresAt = passwordExpiresAt;
    }

    public Integer getFailedAttempts() {
        return failedAttempts;
    }

    public void setFailedAttempts(Integer failedAttempts) {
        this.failedAttempts = failedAttempts;
    }

    public Instant getLockedUntil() {
        return lockedUntil;
    }

    public void setLockedUntil(Instant lockedUntil) {
        this.lockedUntil = lockedUntil;
    }

    public Long getCreatorId() {
        return creatorId;
    }

    public void setCreatorId(Long creatorId) {
        this.creatorId = creatorId;
    }

    public String getCreatorName() {
        return creatorName;
    }

    public void setCreatorName(String creatorName) {
        this.creatorName = creatorName;
    }

    public Long getUpdaterId() {
        return updaterId;
    }

    public void setUpdaterId(Long updaterId) {
        this.updaterId = updaterId;
    }

    public Integer getVersion() {
        return version;
    }

    public void setVersion(Integer version) {
        this.version = version;
    }

    public Instant getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Instant createTime) {
        this.createTime = createTime;
    }

    public Instant getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(Instant updateTime) {
        this.updateTime = updateTime;
    }
}
