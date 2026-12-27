package com.snail.platform.iam.infrastructure.persistence.po.sso;

import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.iam.infrastructure.persistence.po.common.AuditablePo;
import java.time.Instant;

/**
 * 账号外部身份绑定持久化对象，对应 iam_account_identity；租户级表。
 */
@TableName("iam_account_identity")
public class AccountIdentityPo extends AuditablePo {

    /** IAM 内部账号 ID。 */
    private Long accountId;

    /** 身份提供方编码，引用 iam_sso_provider.code。 */
    private String providerCode;

    /** 外部身份唯一标识，如 OIDC sub / 企微 userid。 */
    private String externalSub;

    /** 外部登录名快照，可空。 */
    private String externalUsername;

    /** 外部邮箱快照，可空。 */
    private String externalEmail;

    /** 外部邮箱是否已由提供方验证：1=是，0=否。 */
    private Integer externalEmailVerified;

    /** 外部显示名快照，可空。 */
    private String externalDisplayName;

    /** 绑定来源（MANUAL/ADMIN_LINK/AUTO_FIRST_LOGIN/SCIM）。 */
    private String linkSource;

    /** 绑定状态（ACTIVE/REVOKED）。 */
    private String status;

    /** 绑定时间，UTC。 */
    private Instant linkedAt;

    /** 最近一次经该外部身份登录时间，UTC，可空。 */
    private Instant lastLoginAt;

    /** 解绑时间，UTC，可空。 */
    private Instant revokedAt;

    public Long getAccountId() {
        return accountId;
    }

    public void setAccountId(Long accountId) {
        this.accountId = accountId;
    }

    public String getProviderCode() {
        return providerCode;
    }

    public void setProviderCode(String providerCode) {
        this.providerCode = providerCode;
    }

    public String getExternalSub() {
        return externalSub;
    }

    public void setExternalSub(String externalSub) {
        this.externalSub = externalSub;
    }

    public String getExternalUsername() {
        return externalUsername;
    }

    public void setExternalUsername(String externalUsername) {
        this.externalUsername = externalUsername;
    }

    public String getExternalEmail() {
        return externalEmail;
    }

    public void setExternalEmail(String externalEmail) {
        this.externalEmail = externalEmail;
    }

    public Integer getExternalEmailVerified() {
        return externalEmailVerified;
    }

    public void setExternalEmailVerified(Integer externalEmailVerified) {
        this.externalEmailVerified = externalEmailVerified;
    }

    public String getExternalDisplayName() {
        return externalDisplayName;
    }

    public void setExternalDisplayName(String externalDisplayName) {
        this.externalDisplayName = externalDisplayName;
    }

    public String getLinkSource() {
        return linkSource;
    }

    public void setLinkSource(String linkSource) {
        this.linkSource = linkSource;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getLinkedAt() {
        return linkedAt;
    }

    public void setLinkedAt(Instant linkedAt) {
        this.linkedAt = linkedAt;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    public void setLastLoginAt(Instant lastLoginAt) {
        this.lastLoginAt = lastLoginAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }

    public void setRevokedAt(Instant revokedAt) {
        this.revokedAt = revokedAt;
    }
}
