package com.snail.platform.iam.domain.model;

import java.time.Instant;

/**
 * 账号凭证领域数据，供密码校验、锁定与轮换流程使用。
 */
public class AccountCredentialData extends AuditableData {

    private Long accountId;
    private String credentialType;
    private String status;
    private byte[] secretCipher;
    private String secretHash;
    private Integer keyVersion;
    private Integer mustChangePassword;
    private String forcedChangeReason;
    private String passwordSetSource;
    private Instant passwordChangedAt;
    private Instant passwordExpiresAt;
    private Integer failedAttempts;
    private Instant lockedUntil;

    public Long getAccountId() { return accountId; }
    public void setAccountId(Long accountId) { this.accountId = accountId; }
    public String getCredentialType() { return credentialType; }
    public void setCredentialType(String credentialType) { this.credentialType = credentialType; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public byte[] getSecretCipher() { return secretCipher; }
    public void setSecretCipher(byte[] secretCipher) { this.secretCipher = secretCipher; }
    public String getSecretHash() { return secretHash; }
    public void setSecretHash(String secretHash) { this.secretHash = secretHash; }
    public Integer getKeyVersion() { return keyVersion; }
    public void setKeyVersion(Integer keyVersion) { this.keyVersion = keyVersion; }
    public Integer getMustChangePassword() { return mustChangePassword; }
    public void setMustChangePassword(Integer mustChangePassword) { this.mustChangePassword = mustChangePassword; }
    public String getForcedChangeReason() { return forcedChangeReason; }
    public void setForcedChangeReason(String forcedChangeReason) { this.forcedChangeReason = forcedChangeReason; }
    public String getPasswordSetSource() { return passwordSetSource; }
    public void setPasswordSetSource(String passwordSetSource) { this.passwordSetSource = passwordSetSource; }
    public Instant getPasswordChangedAt() { return passwordChangedAt; }
    public void setPasswordChangedAt(Instant passwordChangedAt) { this.passwordChangedAt = passwordChangedAt; }
    public Instant getPasswordExpiresAt() { return passwordExpiresAt; }
    public void setPasswordExpiresAt(Instant passwordExpiresAt) { this.passwordExpiresAt = passwordExpiresAt; }
    public Integer getFailedAttempts() { return failedAttempts; }
    public void setFailedAttempts(Integer failedAttempts) { this.failedAttempts = failedAttempts; }
    public Instant getLockedUntil() { return lockedUntil; }
    public void setLockedUntil(Instant lockedUntil) { this.lockedUntil = lockedUntil; }
}
