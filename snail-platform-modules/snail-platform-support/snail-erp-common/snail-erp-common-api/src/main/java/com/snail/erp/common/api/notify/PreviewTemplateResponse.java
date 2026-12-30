package com.snail.erp.common.api.notify;

/**
 * 模板预览响应。
 *
 * @param subject 渲染后的标题
 * @param content 渲染后的正文
 * @param locale 实际命中的语言（可能经过回退）
 * @param versionNo 预览的版本号
 */
public record PreviewTemplateResponse(String subject, String content, String locale, Integer versionNo) {
}
