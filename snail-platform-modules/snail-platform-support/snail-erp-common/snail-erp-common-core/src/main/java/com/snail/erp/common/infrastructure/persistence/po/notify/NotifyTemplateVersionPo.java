package com.snail.erp.common.infrastructure.persistence.po.notify;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;

/**
 * 通知模板版本持久化对象，对应 common_notify_template_version。
 */
@TableName("common_notify_template_version")
public class NotifyTemplateVersionPo {

    /** 主键。 */
    @TableId(type = IdType.AUTO)
    public Long id;
    /** 租户 ID。 */
    public Long tenantId;
    /** 模板头 ID。 */
    public Long templateId;
    /** 版本号，从 1 递增。 */
    public Integer versionNo;
    /** 状态 DRAFT/PUBLISHED/RETIRED。 */
    public String status;
    /** 变量 schema JSON 字符串。 */
    public String variableSchema;
    /** 创建人 ID。 */
    public Long creatorId;
    /** 创建人姓名快照。 */
    public String creatorName;
    /** 创建时间 UTC。 */
    public Instant createTime;
    /** 最后更新人 ID。 */
    public Long updaterId;
    /** 最后更新人姓名快照。 */
    public String updaterName;
    /** 最后更新时间 UTC。 */
    public Instant updateTime;
    /** 发布人 ID。 */
    public Long publishedById;
    /** 发布人姓名快照。 */
    public String publishedByName;
    /** 发布时间 UTC。 */
    public Instant publishedAt;
    /** 乐观锁版本。 */
    public Integer version;

    /** @return 主键 */
    public Long getId() { return id; }
    /** @param id 主键 */
    public void setId(Long id) { this.id = id; }
    /** @return 租户 ID */
    public Long getTenantId() { return tenantId; }
    /** @param tenantId 租户 ID */
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    /** @return 模板头 ID */
    public Long getTemplateId() { return templateId; }
    /** @param templateId 模板头 ID */
    public void setTemplateId(Long templateId) { this.templateId = templateId; }
    /** @return 版本号 */
    public Integer getVersionNo() { return versionNo; }
    /** @param versionNo 版本号 */
    public void setVersionNo(Integer versionNo) { this.versionNo = versionNo; }
    /** @return 状态 */
    public String getStatus() { return status; }
    /** @param status 状态 */
    public void setStatus(String status) { this.status = status; }
    /** @return 变量 schema */
    public String getVariableSchema() { return variableSchema; }
    /** @param variableSchema 变量 schema */
    public void setVariableSchema(String variableSchema) { this.variableSchema = variableSchema; }
    /** @return 创建人 ID */
    public Long getCreatorId() { return creatorId; }
    /** @param creatorId 创建人 ID */
    public void setCreatorId(Long creatorId) { this.creatorId = creatorId; }
    /** @return 创建人姓名 */
    public String getCreatorName() { return creatorName; }
    /** @param creatorName 创建人姓名 */
    public void setCreatorName(String creatorName) { this.creatorName = creatorName; }
    /** @return 创建时间 */
    public Instant getCreateTime() { return createTime; }
    /** @param createTime 创建时间 */
    public void setCreateTime(Instant createTime) { this.createTime = createTime; }
    /** @return 更新人 ID */
    public Long getUpdaterId() { return updaterId; }
    /** @param updaterId 更新人 ID */
    public void setUpdaterId(Long updaterId) { this.updaterId = updaterId; }
    /** @return 更新人姓名 */
    public String getUpdaterName() { return updaterName; }
    /** @param updaterName 更新人姓名 */
    public void setUpdaterName(String updaterName) { this.updaterName = updaterName; }
    /** @return 更新时间 */
    public Instant getUpdateTime() { return updateTime; }
    /** @param updateTime 更新时间 */
    public void setUpdateTime(Instant updateTime) { this.updateTime = updateTime; }
    /** @return 发布人 ID */
    public Long getPublishedById() { return publishedById; }
    /** @param publishedById 发布人 ID */
    public void setPublishedById(Long publishedById) { this.publishedById = publishedById; }
    /** @return 发布人姓名 */
    public String getPublishedByName() { return publishedByName; }
    /** @param publishedByName 发布人姓名 */
    public void setPublishedByName(String publishedByName) { this.publishedByName = publishedByName; }
    /** @return 发布时间 */
    public Instant getPublishedAt() { return publishedAt; }
    /** @param publishedAt 发布时间 */
    public void setPublishedAt(Instant publishedAt) { this.publishedAt = publishedAt; }
    /** @return 乐观锁版本 */
    public Integer getVersion() { return version; }
    /** @param version 乐观锁版本 */
    public void setVersion(Integer version) { this.version = version; }
}
