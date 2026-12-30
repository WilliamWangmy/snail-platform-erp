package com.snail.erp.common.api.notify;

import java.time.Instant;

/**
 * 公告已读响应；重复标记返回首次已读时间。
 *
 * @param announcementId 公告 ID
 * @param readAt 首次已读时间 UTC
 */
public record ReadResponse(Long announcementId, Instant readAt) {
}
