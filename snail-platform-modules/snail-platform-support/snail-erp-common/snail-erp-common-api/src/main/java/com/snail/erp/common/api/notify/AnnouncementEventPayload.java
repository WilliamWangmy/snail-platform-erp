package com.snail.erp.common.api.notify;

/**
 * 公告发布/撤回事件载荷，仅含标识与状态，不含标题、正文或受众明细。
 *
 * @param announcementId 公告 ID
 * @param status 公告状态（SCHEDULED/PUBLISHED/WITHDRAWN/EXPIRED）
 */
public record AnnouncementEventPayload(Long announcementId, String status) {
}
