package com.snail.platform.iam.domain.model;

import java.time.Instant;

/**
 * SSO 会话领域数据。
 */
public class SsoSessionData {

    private Long id;
    private Long tenantId;
    private Long accountId;
    private String sid;
    private String issuerCode;
    private String clientId;
    private String status;
    private String logoutReason;
    private Instant logoutAt;
    private Instant expiresAt;
    private Instant loginAt;
    private String idTokenHash;
    private Instant createTime;
    private Long creatorId;
    private String creatorName;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public Long getAccountId() { return accountId; }
    public void setAccountId(Long accountId) { this.accountId = accountId; }
    public String getSid() { return sid; }
    public void setSid(String sid) { this.sid = sid; }
    public String getIssuerCode() { return issuerCode; }
    public void setIssuerCode(String issuerCode) { this.issuerCode = issuerCode; }
    public String getClientId() { return clientId; }
    public void setClientId(String clientId) { this.clientId = clientId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getLogoutReason() { return logoutReason; }
    public void setLogoutReason(String logoutReason) { this.logoutReason = logoutReason; }
    public Instant getLogoutAt() { return logoutAt; }
    public void setLogoutAt(Instant logoutAt) { this.logoutAt = logoutAt; }
    public Instant getExpiresAt() { return expiresAt; }
    public void setExpiresAt(Instant expiresAt) { this.expiresAt = expiresAt; }
    public Instant getLoginAt() { return loginAt; }
    public void setLoginAt(Instant loginAt) { this.loginAt = loginAt; }
    public String getIdTokenHash() { return idTokenHash; }
    public void setIdTokenHash(String idTokenHash) { this.idTokenHash = idTokenHash; }
    public Instant getCreateTime() { return createTime; }
    public void setCreateTime(Instant createTime) { this.createTime = createTime; }
    public Long getCreatorId() { return creatorId; }
    public void setCreatorId(Long creatorId) { this.creatorId = creatorId; }
    public String getCreatorName() { return creatorName; }
    public void setCreatorName(String creatorName) { this.creatorName = creatorName; }
}
