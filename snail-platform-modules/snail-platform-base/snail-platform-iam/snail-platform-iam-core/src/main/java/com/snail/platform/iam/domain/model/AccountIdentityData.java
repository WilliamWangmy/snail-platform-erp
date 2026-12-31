package com.snail.platform.iam.domain.model;

import java.time.Instant;

/**
 * 账号外部身份绑定领域数据。
 */
public class AccountIdentityData extends AuditableData {

    private Long accountId;
    private String providerCode;
    private String externalSub;
    private String externalUsername;
    private String externalEmail;
    private Integer externalEmailVerified;
    private String externalDisplayName;
    private String linkSource;
    private String status;
    private Instant linkedAt;
    private Instant lastLoginAt;
    private Instant revokedAt;

    public Long getAccountId() { return accountId; }
    public void setAccountId(Long accountId) { this.accountId = accountId; }
    public String getProviderCode() { return providerCode; }
    public void setProviderCode(String providerCode) { this.providerCode = providerCode; }
    public String getExternalSub() { return externalSub; }
    public void setExternalSub(String externalSub) { this.externalSub = externalSub; }
    public String getExternalUsername() { return externalUsername; }
    public void setExternalUsername(String externalUsername) { this.externalUsername = externalUsername; }
    public String getExternalEmail() { return externalEmail; }
    public void setExternalEmail(String externalEmail) { this.externalEmail = externalEmail; }
    public Integer getExternalEmailVerified() { return externalEmailVerified; }
    public void setExternalEmailVerified(Integer externalEmailVerified) { this.externalEmailVerified = externalEmailVerified; }
    public String getExternalDisplayName() { return externalDisplayName; }
    public void setExternalDisplayName(String externalDisplayName) { this.externalDisplayName = externalDisplayName; }
    public String getLinkSource() { return linkSource; }
    public void setLinkSource(String linkSource) { this.linkSource = linkSource; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getLinkedAt() { return linkedAt; }
    public void setLinkedAt(Instant linkedAt) { this.linkedAt = linkedAt; }
    public Instant getLastLoginAt() { return lastLoginAt; }
    public void setLastLoginAt(Instant lastLoginAt) { this.lastLoginAt = lastLoginAt; }
    public Instant getRevokedAt() { return revokedAt; }
    public void setRevokedAt(Instant revokedAt) { this.revokedAt = revokedAt; }
}
