package com.snail.erp.common.api.notify;

import java.time.Instant;

/**
 * 收件箱消息详情视图，正文为渲染后的纯文本快照。
 *
 * @param id 收件箱条目 ID
 * @param messageId 消息 ID
 * @param title 标题
 * @param content 完整正文（纯文本）
 * @param linkUrl 站内跳转链接，可空
 * @param category 通知分类
 * @param priority 优先级
 * @param read 是否已读
 * @param readAt 首次已读时间 UTC，未读为空
 * @param createTime 入箱时间 UTC
 * @param expireAt 过期时间 UTC，可空
 */
public record InboxMessageDetailDto(
        Long id,
        Long messageId,
        String title,
        String content,
        String linkUrl,
        String category,
        String priority,
        boolean read,
        Instant readAt,
        Instant createTime,
        Instant expireAt) {
}
