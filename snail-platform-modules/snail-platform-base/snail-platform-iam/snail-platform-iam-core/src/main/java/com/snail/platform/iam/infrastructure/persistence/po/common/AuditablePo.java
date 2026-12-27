package com.snail.platform.iam.infrastructure.persistence.po.common;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.Version;
import java.time.Instant;

/**
 * IAM 租户级主数据持久化基类：集中自增主键、租户、五列审计、逻辑删除与乐观锁版本字段。
 */
public abstract class AuditablePo {

    /** 主键，数据库自增。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属租户 ID，来自可信租户上下文。 */
    private Long tenantId;

    /** 创建人 ID，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private Long creatorId;

    /** 创建人显示名快照，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private String creatorName;

    /** 创建时间（UTC），由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private Instant createTime;

    /** 最后更新人 ID，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updaterId;

    /** 最后更新时间（UTC），由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Instant updateTime;

    /** 逻辑删除标记，IAM 业务表不物理删除。 */
    @TableLogic
    private Integer deleted;

    /** 乐观锁版本号。 */
    @Version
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

    public Integer getDeleted() {
        return deleted;
    }

    public void setDeleted(Integer deleted) {
        this.deleted = deleted;
    }

    public Integer getVersion() {
        return version;
    }

    public void setVersion(Integer version) {
        this.version = version;
    }
}
