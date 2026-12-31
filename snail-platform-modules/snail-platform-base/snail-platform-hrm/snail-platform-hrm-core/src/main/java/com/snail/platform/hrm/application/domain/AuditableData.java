package com.snail.platform.hrm.application.domain;

import java.time.Instant;

/**
 * 应用层可审计主数据基类：隔离持久化对象，仅保留业务所需的标识、租户、审计与版本信息。
 */
public abstract class AuditableData {

    /** 主键。 */
    private Long id;
    /** 租户 ID。 */
    private Long tenantId;
    /** 创建人 ID。 */
    private Long creatorId;
    /** 创建人姓名快照。 */
    private String creatorName;
    /** 创建时间。 */
    private Instant createTime;
    /** 最后更新人 ID。 */
    private Long updaterId;
    /** 最后更新时间。 */
    private Instant updateTime;
    /** 乐观锁版本号。 */
    private Integer version;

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
    }

    public Instant getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Instant createTime) {
        this.createTime = createTime;
    }

    public Long getUpdaterId() {
        return updaterId;
    }

    public void setUpdaterId(Long updaterId) {
        this.updaterId = updaterId;
    }

    public Instant getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(Instant updateTime) {
        this.updateTime = updateTime;
    }

    public Integer getVersion() {
        return version;
    }

    public void setVersion(Integer version) {
        this.version = version;
    }
}
