package com.snail.platform.iam.domain.model;

import java.time.Instant;

/**
 * 租户领域数据，供 seed 与登录流程使用，不暴露持久化 PO。
 */
public class TenantData {

    private Long id;
    private String code;
    private String name;
    private Long defaultLegalEntityId;
    private String defaultIssuerCode;
    private String status;
    private Integer localLoginEnabled;
    private Long creatorId;
    private String creatorName;
    private Instant createTime;
    private Long updaterId;
    private Instant updateTime;
    private Integer deleted;
    private Integer version;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Long getDefaultLegalEntityId() { return defaultLegalEntityId; }
    public void setDefaultLegalEntityId(Long defaultLegalEntityId) { this.defaultLegalEntityId = defaultLegalEntityId; }
    public String getDefaultIssuerCode() { return defaultIssuerCode; }
    public void setDefaultIssuerCode(String defaultIssuerCode) { this.defaultIssuerCode = defaultIssuerCode; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Integer getLocalLoginEnabled() { return localLoginEnabled; }
    public void setLocalLoginEnabled(Integer localLoginEnabled) { this.localLoginEnabled = localLoginEnabled; }
    public Long getCreatorId() { return creatorId; }
    public void setCreatorId(Long creatorId) { this.creatorId = creatorId; }
    public String getCreatorName() { return creatorName; }
    public void setCreatorName(String creatorName) { this.creatorName = creatorName; }
    public Instant getCreateTime() { return createTime; }
    public void setCreateTime(Instant createTime) { this.createTime = createTime; }
    public Long getUpdaterId() { return updaterId; }
    public void setUpdaterId(Long updaterId) { this.updaterId = updaterId; }
    public Instant getUpdateTime() { return updateTime; }
    public void setUpdateTime(Instant updateTime) { this.updateTime = updateTime; }
    public Integer getDeleted() { return deleted; }
    public void setDeleted(Integer deleted) { this.deleted = deleted; }
    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }
}
