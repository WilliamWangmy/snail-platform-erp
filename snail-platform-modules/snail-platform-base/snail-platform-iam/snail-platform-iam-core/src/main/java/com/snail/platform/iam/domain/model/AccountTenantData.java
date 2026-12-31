package com.snail.platform.iam.domain.model;

/**
 * 账号与法人实体绑定领域数据。
 */
public class AccountTenantData extends AuditableData {

    private Long accountId;
    private Long legalEntityId;
    private Integer isPrimary;
    private String status;

    public Long getAccountId() { return accountId; }
    public void setAccountId(Long accountId) { this.accountId = accountId; }
    public Long getLegalEntityId() { return legalEntityId; }
    public void setLegalEntityId(Long legalEntityId) { this.legalEntityId = legalEntityId; }
    public Integer getIsPrimary() { return isPrimary; }
    public void setIsPrimary(Integer isPrimary) { this.isPrimary = isPrimary; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
