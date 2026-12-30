package com.snail.erp.common.api.notify;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 模板某语言内容请求。
 *
 * @param locale BCP 47 语言标签，必须在支持列表内
 * @param subject 标题模板（纯文本，≤200 字符，支持变量）
 * @param content 正文模板（纯文本，支持变量，渲染时严格校验）
 */
public record TemplateContentRequest(
        @NotBlank @Size(max = 16) String locale,
        @NotBlank @Size(max = 200) String subject,
        @NotBlank String content) {
}
