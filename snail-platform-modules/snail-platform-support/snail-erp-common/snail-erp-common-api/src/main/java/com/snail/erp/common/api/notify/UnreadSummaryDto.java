package com.snail.erp.common.api.notify;

/**
 * 当前用户未读数汇总。
 *
 * @param notificationUnread 站内信未读数
 * @param announcementUnread 公告未读数
 * @param totalUnread 两者之和
 */
public record UnreadSummaryDto(long notificationUnread, long announcementUnread, long totalUnread) {
}
