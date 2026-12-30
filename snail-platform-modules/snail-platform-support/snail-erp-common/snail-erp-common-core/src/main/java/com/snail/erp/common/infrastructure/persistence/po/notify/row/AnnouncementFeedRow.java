package com.snail.erp.common.infrastructure.persistence.po.notify.row;

import java.time.Instant;

/**
 * 门户公告列表投影行：可见公告 + 当前用户已读时间。
 */
public class AnnouncementFeedRow {

    /** 公告 ID。 */
    public Long id;
    /** 公告编码。 */
    public String announcementCode;
    /** 分类。 */
    public String category;
    /** 优先级。 */
    public String priority;
    /** 是否置顶 0/1。 */
    public Integer pinned;
    /** 生效时间。 */
    public Instant publishAt;
    /** 过期时间。 */
    public Instant expireAt;
    /** 当前用户已读时间，未读为空。 */
    public Instant readAt;

    /** @return 公告 ID */
    public Long getId() { return id; }
    /** @param id 公告 ID */
    public void setId(Long id) { this.id = id; }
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
    /** @return 生效时间 */
    public Instant getPublishAt() { return publishAt; }
    /** @param publishAt 生效时间 */
    public void setPublishAt(Instant publishAt) { this.publishAt = publishAt; }
    /** @return 过期时间 */
    public Instant getExpireAt() { return expireAt; }
    /** @param expireAt 过期时间 */
    public void setExpireAt(Instant expireAt) { this.expireAt = expireAt; }
    /** @return 已读时间 */
    public Instant getReadAt() { return readAt; }
    /** @param readAt 已读时间 */
    public void setReadAt(Instant readAt) { this.readAt = readAt; }
}
