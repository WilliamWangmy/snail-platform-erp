package com.snail.platform.iam.domain.model;

import java.time.Instant;

/**
 * 账号角色授权领域数据。
 */
public class AccountRoleData extends AuditableData {

    private Long accountId;
    private Long roleId;
    private String status;
    private Instant validFrom;
    private Instant validTo;

    public Long getAccountId() { return accountId; }
    public void setAccountId(Long accountId) { this.accountId = accountId; }
    public Long getRoleId() { return roleId; }
    public void setRoleId(Long roleId) { this.roleId = roleId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getValidFrom() { return validFrom; }
    public void setValidFrom(Instant validFrom) { this.validFrom = validFrom; }
    public Instant getValidTo() { return validTo; }
    public void setValidTo(Instant validTo) { this.validTo = validTo; }
}
