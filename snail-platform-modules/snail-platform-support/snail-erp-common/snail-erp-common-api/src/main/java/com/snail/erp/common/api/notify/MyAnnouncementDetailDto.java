package com.snail.erp.common.api.notify;

import java.time.Instant;
import java.util.List;

/**
 * 当前用户可见的公告详情（标题/正文按语言回退后的结果）。
 *
 * @param id 公告 ID
 * @param title 回退后的标题
 * @param content 回退后的清洗富文本正文
 * @param locale 实际命中的语言
 * @param category 分类
 * @param priority 优先级
 * @param pinned 是否置顶
 * @param publishAt 计划/实际生效时间
 * @param expireAt 过期时间，可空
 * @param read 当前用户是否已读
 * @param readAt 当前用户首次已读时间，可空
 * @param files 附件列表
 */
public record MyAnnouncementDetailDto(
        Long id,
        String title,
        String content,
        String locale,
        String category,
        String priority,
        boolean pinned,
        Instant publishAt,
        Instant expireAt,
        boolean read,
        Instant readAt,
        List<AnnouncementFileDto> files) {
}
