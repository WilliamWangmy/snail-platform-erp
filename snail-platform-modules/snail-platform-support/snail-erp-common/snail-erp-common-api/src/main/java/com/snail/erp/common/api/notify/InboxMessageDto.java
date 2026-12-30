package com.snail.erp.common.api.notify;

import java.time.Instant;

/**
 * 收件箱消息摘要视图（不返回完整长正文）。
 *
 * @param id 收件箱条目 ID（common_notify_inbox.id）
 * @param messageId 消息 ID
 * @param title 标题（消息 subject）
 * @param summary 正文摘要，截断至约 120 字符
 * @param linkUrl 站内跳转链接，可空
 * @param category 通知分类
 * @param priority 优先级
 * @param read 是否已读
 * @param readAt 首次已读时间 UTC，未读为空
 * @param createTime 入箱时间 UTC
 * @param expireAt 消息过期时间 UTC，可空
 */
public record InboxMessageDto(
        Long id,
        Long messageId,
        String title,
        String summary,
        String linkUrl,
        String category,
        String priority,
        boolean read,
        Instant readAt,
        Instant createTime,
        Instant expireAt) {
}
