package com.snail.erp.common.infrastructure.persistence.po.notify;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;

/**
 * 公告主档持久化对象，对应 common_notify_announcement。
 */
@TableName("common_notify_announcement")
public class NotifyAnnouncementPo {

    /** 主键。 */
    @TableId(type = IdType.AUTO)
    public Long id;
    /** 租户 ID。 */
    public Long tenantId;
    /** 公告编码，租户内唯一。 */
    public String announcementCode;
    /** 公告分类。 */
    public String category;
    /** 优先级。 */
    public String priority;
    /** 是否置顶：1 是 0 否。 */
    public Integer pinned;
    /** 公告状态。 */
    public String status;
    /** 受众类型 ALL/USER。 */
    public String audienceType;
    /** 计划/实际生效时间。 */
    public Instant publishAt;
    /** 过期时间。 */
    public Instant expireAt;
    /** 实际发布时刻。 */
    public Instant publishedAt;
    /** 撤回时刻。 */
    public Instant withdrawnAt;
    /** 发布人 ID。 */
    public Long publisherId;
    /** 发布人姓名快照。 */
    public String publisherName;
    /** 撤回人 ID。 */
    public Long withdrawerId;
    /** 撤回人姓名快照。 */
    public String withdrawerName;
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
    /** @return 公告编码 */
    public String getAnnouncementCode() { return announcementCode; }
    /** @param announcementCode 公告编码 */
    public void setAnnouncementCode(String announcementCode) { this.announcementCode = announcementCode; }
    /** @return 分类 */
    public String getCategory() { return category; }
    /** @param category 分类 */
    public void setCategory(String category) { this.category = category; }
    /** @return 优先级 */
    public String getPriority() { return priority; }
    /** @param priority 优先级 */
    public void setPriority(String priority) { this.priority = priority; }
    /** @return 是否置顶 */
    public Integer getPinned() { return pinned; }
    /** @param pinned 是否置顶 */
    public void setPinned(Integer pinned) { this.pinned = pinned; }
    /** @return 状态 */
    public String getStatus() { return status; }
    /** @param status 状态 */
    public void setStatus(String status) { this.status = status; }
    /** @return 受众类型 */
    public String getAudienceType() { return audienceType; }
    /** @param audienceType 受众类型 */
    public void setAudienceType(String audienceType) { this.audienceType = audienceType; }
    /** @return 生效时间 */
    public Instant getPublishAt() { return publishAt; }
    /** @param publishAt 生效时间 */
    public void setPublishAt(Instant publishAt) { this.publishAt = publishAt; }
    /** @return 过期时间 */
    public Instant getExpireAt() { return expireAt; }
    /** @param expireAt 过期时间 */
    public void setExpireAt(Instant expireAt) { this.expireAt = expireAt; }
    /** @return 实际发布时刻 */
    public Instant getPublishedAt() { return publishedAt; }
    /** @param publishedAt 实际发布时刻 */
    public void setPublishedAt(Instant publishedAt) { this.publishedAt = publishedAt; }
    /** @return 撤回时刻 */
    public Instant getWithdrawnAt() { return withdrawnAt; }
    /** @param withdrawnAt 撤回时刻 */
    public void setWithdrawnAt(Instant withdrawnAt) { this.withdrawnAt = withdrawnAt; }
    /** @return 发布人 ID */
    public Long getPublisherId() { return publisherId; }
    /** @param publisherId 发布人 ID */
    public void setPublisherId(Long publisherId) { this.publisherId = publisherId; }
    /** @return 发布人姓名 */
    public String getPublisherName() { return publisherName; }
    /** @param publisherName 发布人姓名 */
    public void setPublisherName(String publisherName) { this.publisherName = publisherName; }
    /** @return 撤回人 ID */
    public Long getWithdrawerId() { return withdrawerId; }
    /** @param withdrawerId 撤回人 ID */
    public void setWithdrawerId(Long withdrawerId) { this.withdrawerId = withdrawerId; }
    /** @return 撤回人姓名 */
    public String getWithdrawerName() { return withdrawerName; }
    /** @param withdrawerName 撤回人姓名 */
    public void setWithdrawerName(String withdrawerName) { this.withdrawerName = withdrawerName; }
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
