package com.snail.erp.common.infrastructure.persistence.po.notify;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;

/**
 * 通知消息快照持久化对象，对应 common_notify_message。
 */
@TableName("common_notify_message")
public class NotifyMessagePo {

    /** 主键。 */
    @TableId(type = IdType.AUTO)
    public Long id;
    /** 租户 ID。 */
    public Long tenantId;
    /** 模板编码快照。 */
    public String templateCode;
    /** 模板版本号快照。 */
    public Integer templateVersion;
    /** 通道。 */
    public String channel;
    /** 通知分类快照。 */
    public String category;
    /** 渲染语言。 */
    public String locale;
    /** 渲染后的标题快照。 */
    public String subject;
    /** 渲染后的正文快照（纯文本）。 */
    public String content;
    /** 站内跳转链接。 */
    public String linkUrl;
    /** 优先级。 */
    public String priority;
    /** 业务类型。 */
    public String bizType;
    /** 业务对象 ID。 */
    public String bizId;
    /** 发送幂等键。 */
    public String dedupeKey;
    /** 计划发送时间 UTC。 */
    public Instant scheduledAt;
    /** 过期时间 UTC。 */
    public Instant expireAt;
    /** 消息状态。 */
    public String status;
    /** 发起人 ID。 */
    public Long creatorId;
    /** 创建时间 UTC。 */
    public Instant createTime;
    /** 更新时间 UTC。 */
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
    /** @return 模板版本号 */
    public Integer getTemplateVersion() { return templateVersion; }
    /** @param templateVersion 模板版本号 */
    public void setTemplateVersion(Integer templateVersion) { this.templateVersion = templateVersion; }
    /** @return 通道 */
    public String getChannel() { return channel; }
    /** @param channel 通道 */
    public void setChannel(String channel) { this.channel = channel; }
    /** @return 通知分类 */
    public String getCategory() { return category; }
    /** @param category 通知分类 */
    public void setCategory(String category) { this.category = category; }
    /** @return 渲染语言 */
    public String getLocale() { return locale; }
    /** @param locale 渲染语言 */
    public void setLocale(String locale) { this.locale = locale; }
    /** @return 标题快照 */
    public String getSubject() { return subject; }
    /** @param subject 标题快照 */
    public void setSubject(String subject) { this.subject = subject; }
    /** @return 正文快照 */
    public String getContent() { return content; }
    /** @param content 正文快照 */
    public void setContent(String content) { this.content = content; }
    /** @return 跳转链接 */
    public String getLinkUrl() { return linkUrl; }
    /** @param linkUrl 跳转链接 */
    public void setLinkUrl(String linkUrl) { this.linkUrl = linkUrl; }
    /** @return 优先级 */
    public String getPriority() { return priority; }
    /** @param priority 优先级 */
    public void setPriority(String priority) { this.priority = priority; }
    /** @return 业务类型 */
    public String getBizType() { return bizType; }
    /** @param bizType 业务类型 */
    public void setBizType(String bizType) { this.bizType = bizType; }
    /** @return 业务对象 ID */
    public String getBizId() { return bizId; }
    /** @param bizId 业务对象 ID */
    public void setBizId(String bizId) { this.bizId = bizId; }
    /** @return 幂等键 */
    public String getDedupeKey() { return dedupeKey; }
    /** @param dedupeKey 幂等键 */
    public void setDedupeKey(String dedupeKey) { this.dedupeKey = dedupeKey; }
    /** @return 计划发送时间 */
    public Instant getScheduledAt() { return scheduledAt; }
    /** @param scheduledAt 计划发送时间 */
    public void setScheduledAt(Instant scheduledAt) { this.scheduledAt = scheduledAt; }
    /** @return 过期时间 */
    public Instant getExpireAt() { return expireAt; }
    /** @param expireAt 过期时间 */
    public void setExpireAt(Instant expireAt) { this.expireAt = expireAt; }
    /** @return 消息状态 */
    public String getStatus() { return status; }
    /** @param status 消息状态 */
    public void setStatus(String status) { this.status = status; }
    /** @return 发起人 ID */
    public Long getCreatorId() { return creatorId; }
    /** @param creatorId 发起人 ID */
    public void setCreatorId(Long creatorId) { this.creatorId = creatorId; }
    /** @return 创建时间 */
    public Instant getCreateTime() { return createTime; }
    /** @param createTime 创建时间 */
    public void setCreateTime(Instant createTime) { this.createTime = createTime; }
    /** @return 更新时间 */
    public Instant getUpdateTime() { return updateTime; }
    /** @param updateTime 更新时间 */
    public void setUpdateTime(Instant updateTime) { this.updateTime = updateTime; }
    /** @return 乐观锁版本 */
    public Integer getVersion() { return version; }
    /** @param version 乐观锁版本 */
    public void setVersion(Integer version) { this.version = version; }
}
