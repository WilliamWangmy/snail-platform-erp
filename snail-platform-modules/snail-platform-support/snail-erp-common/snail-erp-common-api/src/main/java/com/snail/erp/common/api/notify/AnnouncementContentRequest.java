package com.snail.erp.common.api.notify;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 公告某语言内容请求。
 *
 * @param locale 语言标签，必须在支持列表内
 * @param title 纯文本标题，≤200 字符
 * @param content 富文本正文，服务端白名单清洗后存储
 */
public record AnnouncementContentRequest(
        @NotBlank @Size(max = 16) String locale,
        @NotBlank @Size(max = 200) String title,
        @NotBlank String content) {
}
