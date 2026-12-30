package com.snail.erp.common.api.notify;

/**
 * 模板某语言内容视图。
 *
 * @param locale 语言标签
 * @param subject 标题模板
 * @param content 正文模板
 */
public record TemplateContentDto(String locale, String subject, String content) {
}
