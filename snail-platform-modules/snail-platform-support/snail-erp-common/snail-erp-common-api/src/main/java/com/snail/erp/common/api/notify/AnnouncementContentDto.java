package com.snail.erp.common.api.notify;

/**
 * 公告某语言内容视图（正文为服务端清洗后的富文本）。
 *
 * @param locale 语言标签
 * @param title 标题
 * @param content 清洗后的富文本正文
 */
public record AnnouncementContentDto(String locale, String title, String content) {
}
