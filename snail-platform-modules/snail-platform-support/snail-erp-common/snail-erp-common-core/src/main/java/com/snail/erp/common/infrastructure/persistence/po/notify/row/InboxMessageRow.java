package com.snail.erp.common.infrastructure.persistence.po.notify.row;

import java.time.Instant;

/**
 * 收件箱与消息快照的联表投影行，供「我的通知」读写使用。
 */
public class InboxMessageRow {

    /** 收件箱条目 ID。 */
    public Long id;
    /** 消息 ID。 */
    public Long messageId;
    /** 收件用户 ID。 */
    public Long recipientUserId;
    /** 消息标题快照。 */
    public String title;
    /** 消息正文快照（纯文本）。 */
    public String content;
    /** 站内跳转链接。 */
    public String linkUrl;
    /** 通知分类。 */
    public String category;
    /** 优先级。 */
    public String priority;
    /** 首次已读时间。 */
    public Instant readAt;
    /** 归档时间。 */
    public Instant archivedAt;
    /** 软删除时间。 */
    public Instant deletedAt;
    /** 入箱时间。 */
    public Instant createTime;
    /** 更新时间。 */
    public Instant updateTime;
    /** 消息过期时间。 */
    public Instant expireAt;

    /** @return 收件箱条目 ID */
    public Long getId() { return id; }
    /** @param id 收件箱条目 ID */
    public void setId(Long id) { this.id = id; }
    /** @return 消息 ID */
    public Long getMessageId() { return messageId; }
    /** @param messageId 消息 ID */
    public void setMessageId(Long messageId) { this.messageId = messageId; }
    /** @return 收件用户 ID */
    public Long getRecipientUserId() { return recipientUserId; }
    /** @param recipientUserId 收件用户 ID */
    public void setRecipientUserId(Long recipientUserId) { this.recipientUserId = recipientUserId; }
    /** @return 标题 */
    public String getTitle() { return title; }
    /** @param title 标题 */
    public void setTitle(String title) { this.title = title; }
    /** @return 正文 */
    public String getContent() { return content; }
    /** @param content 正文 */
    public void setContent(String content) { this.content = content; }
    /** @return 跳转链接 */
    public String getLinkUrl() { return linkUrl; }
    /** @param linkUrl 跳转链接 */
    public void setLinkUrl(String linkUrl) { this.linkUrl = linkUrl; }
    /** @return 通知分类 */
    public String getCategory() { return category; }
    /** @param category 通知分类 */
    public void setCategory(String category) { this.category = category; }
    /** @return 优先级 */
    public String getPriority() { return priority; }
    /** @param priority 优先级 */
    public void setPriority(String priority) { this.priority = priority; }
    /** @return 已读时间 */
    public Instant getReadAt() { return readAt; }
    /** @param readAt 已读时间 */
    public void setReadAt(Instant readAt) { this.readAt = readAt; }
    /** @return 归档时间 */
    public Instant getArchivedAt() { return archivedAt; }
    /** @param archivedAt 归档时间 */
    public void setArchivedAt(Instant archivedAt) { this.archivedAt = archivedAt; }
    /** @return 软删除时间 */
    public Instant getDeletedAt() { return deletedAt; }
    /** @param deletedAt 软删除时间 */
    public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }
    /** @return 入箱时间 */
    public Instant getCreateTime() { return createTime; }
    /** @param createTime 入箱时间 */
    public void setCreateTime(Instant createTime) { this.createTime = createTime; }
    /** @return 更新时间 */
    public Instant getUpdateTime() { return updateTime; }
    /** @param updateTime 更新时间 */
    public void setUpdateTime(Instant updateTime) { this.updateTime = updateTime; }
    /** @return 过期时间 */
    public Instant getExpireAt() { return expireAt; }
    /** @param expireAt 过期时间 */
    public void setExpireAt(Instant expireAt) { this.expireAt = expireAt; }
}
