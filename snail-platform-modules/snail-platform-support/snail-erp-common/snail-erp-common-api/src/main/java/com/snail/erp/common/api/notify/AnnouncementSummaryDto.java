package com.snail.erp.common.api.notify;

import java.time.Instant;

/**
 * 公告摘要视图，用于管理端列表与门户列表。
 *
 * @param id 公告 ID
 * @param announcementCode 公告编码（门户列表可为空）
 * @param title 按当前语言回退后的标题
 * @param summary 清洗后正文的纯文本摘要（约 120 字符）
 * @param category 分类
 * @param priority 优先级
 * @param pinned 是否置顶
 * @param publishAt 计划/实际生效时间
 * @param expireAt 过期时间，可空
 * @param read 当前用户是否已读（管理端列表恒为 false）
 * @param readAt 当前用户首次已读时间，可空
 */
public record AnnouncementSummaryDto(
        Long id,
        String announcementCode,
        String title,
        String summary,
        String category,
        String priority,
        boolean pinned,
        Instant publishAt,
        Instant expireAt,
        boolean read,
        Instant readAt) {
}
