package com.snail.platform.iam.infrastructure.persistence.po.sso;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;

/**
 * SSO 会话持久化对象，对应 iam_sso_session；只追加日志型表，sid 仅用于 SLO 对账、不写入 JWT。
 */
@TableName("iam_sso_session")
public class SsoSessionPo {

    /** 主键，数据库自增。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 租户 ID。 */
    private Long tenantId;

    /** 账号 ID。 */
    private Long accountId;

    /** Keycloak 会话标识，仅用于登出对账。 */
    private String sid;

    /** 发行方编码，逻辑引用 iam_idp_issuer.code。 */
    private String issuerCode;

    /** 客户端标识。 */
    private String clientId;

    /** 会话状态（ACTIVE/LOGGED_OUT/SSO_LOGOUT/ADMIN_FORCE/EXPIRED）。 */
    private String status;

    /** 登出原因（USER_LOGOUT/SSO_LOGOUT/ADMIN_FORCE/EXPIRED），ACTIVE 时必须为空。 */
    private String logoutReason;

    /** 登出时刻，UTC，ACTIVE 时必须为空。 */
    private Instant logoutAt;

    /** 会话过期时刻，UTC。 */
    private Instant expiresAt;

    /** 登录时刻，UTC（数据库非空列）。 */
    private Instant loginAt;

    /** id_token 的 HMAC 摘要，仅用于登出对账，禁止存原始令牌。 */
    private String idTokenHash;

    /** 创建时间（UTC），由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private Instant createTime;





    /** 创建人 ID，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private Long creatorId;
    /** 创建人姓名快照，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private String creatorName;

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

    public String getSid() {
        return sid;
    }

    public void setSid(String sid) {
        this.sid = sid;
    }

    public String getIssuerCode() {
        return issuerCode;
    }

    public void setIssuerCode(String issuerCode) {
        this.issuerCode = issuerCode;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getLogoutReason() {
        return logoutReason;
    }

    public void setLogoutReason(String logoutReason) {
        this.logoutReason = logoutReason;
    }

    public Instant getLogoutAt() {
        return logoutAt;
    }

    public void setLogoutAt(Instant logoutAt) {
        this.logoutAt = logoutAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void setExpiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
    }

    public Instant getLoginAt() {
        return loginAt;
    }

    public void setLoginAt(Instant loginAt) {
        this.loginAt = loginAt;
    }

    public String getIdTokenHash() {
        return idTokenHash;
    }

    public void setIdTokenHash(String idTokenHash) {
        this.idTokenHash = idTokenHash;
    }

    public Instant getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Instant createTime) {
        this.createTime = createTime;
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
    }}
