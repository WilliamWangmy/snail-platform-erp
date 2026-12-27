package com.snail.platform.iam.infrastructure.persistence.po.audit;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.framework.data.audit.NoAuditColumns;
import java.time.Instant;

/**
 * IAM 审计日志持久化对象，对应 iam_audit_log；只追加日志型表。
 *
 * <p>V0.2 起 tenant_id 可空：平台级动作（客户端/权限码/发行方等平台表管理）记 NULL，
 * 租户级动作由服务层显式写入；本表已加入 platform-tables 白名单退出租户拦截器。
 * 本表无 creator/updater 审计列，用 {@link NoAuditColumns} 显式豁免审计校验。</p>
 */
@TableName("iam_audit_log")
@NoAuditColumns
public class AuditLogPo {

    /** 主键，数据库自增。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 租户 ID；平台级动作为 NULL。 */
    private Long tenantId;

    /** 事件类型（LOGIN_SUCCESS/PERMISSION_CHANGE 等，见 V1 DDL CHECK）。 */
    private String eventType;

    /** 主体类型（USER/CLIENT/SYSTEM）。 */
    private String principalType;

    /** 账号 ID；client/system 主体为空。 */
    private Long accountId;

    /** 令牌 sub 或主体标识。 */
    private String subject;

    /** 令牌所属客户端标识。 */
    private String clientId;

    /** 链路追踪标识，仅用于观测。 */
    private String traceId;

    /** 结果（SUCCESS/FAILURE/DENIED）。 */
    private String result;

    /** 受控摘要 JSON，禁止令牌/密码/敏感载荷。 */
    private String detail;

    /** 事件发生时刻，UTC。 */
    private Instant occurredAt;

    /** 审计落库时刻（UTC），由 IamAuditWriter 写入；本表无 creator/updater 审计列，不走审计填充。 */
    private Instant createdAt;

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

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getPrincipalType() {
        return principalType;
    }

    public void setPrincipalType(String principalType) {
        this.principalType = principalType;
    }

    public Long getAccountId() {
        return accountId;
    }

    public void setAccountId(Long accountId) {
        this.accountId = accountId;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId;
    }

    public String getResult() {
        return result;
    }

    public void setResult(String result) {
        this.result = result;
    }

    public String getDetail() {
        return detail;
    }

    public void setDetail(String detail) {
        this.detail = detail;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(Instant occurredAt) {
        this.occurredAt = occurredAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}
