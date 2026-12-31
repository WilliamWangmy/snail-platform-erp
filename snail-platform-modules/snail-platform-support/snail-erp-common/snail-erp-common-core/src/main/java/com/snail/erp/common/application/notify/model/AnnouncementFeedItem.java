package com.snail.erp.common.application.notify.model;

import java.time.Instant;

/**
 * 门户公告列表项：可见公告摘要与当前用户已读时间。
 */
public class AnnouncementFeedItem {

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
}
