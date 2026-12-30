package com.snail.erp.common.infrastructure.persistence.po.notify;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;

/**
 * 通知模板头持久化对象，对应 common_notify_template。
 */
@TableName("common_notify_template")
public class NotifyTemplatePo {

    /** 主键。 */
    @TableId(type = IdType.AUTO)
    public Long id;
    /** 租户 ID。 */
    public Long tenantId;
    /** 模板编码，租户+通道内唯一。 */
    public String templateCode;
    /** 通道，P0 仅 IN_APP。 */
    public String channel;
    /** 通知分类。 */
    public String category;
    /** 展示名。 */
    public String name;
    /** 状态 DRAFT/DISABLED/ENABLED。 */
    public String status;
    /** 当前启用版本号。 */
    public Integer activeVersion;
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
    /** @return 模板编码 */
    public String getTemplateCode() { return templateCode; }
    /** @param templateCode 模板编码 */
    public void setTemplateCode(String templateCode) { this.templateCode = templateCode; }
    /** @return 通道 */
    public String getChannel() { return channel; }
    /** @param channel 通道 */
    public void setChannel(String channel) { this.channel = channel; }
    /** @return 通知分类 */
    public String getCategory() { return category; }
    /** @param category 通知分类 */
    public void setCategory(String category) { this.category = category; }
    /** @return 展示名 */
    public String getName() { return name; }
    /** @param name 展示名 */
    public void setName(String name) { this.name = name; }
    /** @return 状态 */
    public String getStatus() { return status; }
    /** @param status 状态 */
    public void setStatus(String status) { this.status = status; }
    /** @return 当前启用版本号 */
    public Integer getActiveVersion() { return activeVersion; }
    /** @param activeVersion 当前启用版本号 */
    public void setActiveVersion(Integer activeVersion) { this.activeVersion = activeVersion; }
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
    /** @return 乐观锁版本 */
    public Integer getVersion() { return version; }
    /** @param version 乐观锁版本 */
    public void setVersion(Integer version) { this.version = version; }
}
