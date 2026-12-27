package com.snail.platform.iam.infrastructure.persistence.po.account;

import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.iam.infrastructure.persistence.po.common.AuditablePo;

/**
 * 账号租户归属持久化对象，对应 iam_account_tenant；同一 (tenant_id, account_id) 下最多一条主法人
 * 由服务层事务内加锁保证（MySQL 无部分唯一索引）。
 */
@TableName("iam_account_tenant")
public class AccountTenantPo extends AuditablePo {

    /** 账号 ID。 */
    private Long accountId;

    /** 法人 ID。 */
    private Long legalEntityId;

    /** 是否主法人：1=是，0=否。 */
    private Integer isPrimary;

    /** 归属状态（ACTIVE/DETACHED）。 */
    private String status;

    public Long getAccountId() {
        return accountId;
    }

    public void setAccountId(Long accountId) {
        this.accountId = accountId;
    }

    public Long getLegalEntityId() {
        return legalEntityId;
    }

    public void setLegalEntityId(Long legalEntityId) {
        this.legalEntityId = legalEntityId;
    }

    public Integer getIsPrimary() {
        return isPrimary;
    }

    public void setIsPrimary(Integer isPrimary) {
        this.isPrimary = isPrimary;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
