package com.snail.erp.common.application.notify;

import com.snail.erp.common.api.error.CommonErrorCode;
import com.snail.platform.framework.core.error.BizException;
import java.util.Locale;
import java.util.regex.Pattern;
import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;

/**
 * 公告内容安全支持：富文本白名单清洗（OWASP Java HTML Sanitizer）与纯文本摘要提取。
 */
public final class AnnouncementHtmlSupport {

    /** 富文本白名单：段落/换行/强调/列表/标题/引用/链接/图片，禁止脚本、样式、iframe、表单与事件属性。 */
    private static final PolicyFactory POLICY = new HtmlPolicyBuilder()
            .allowElements("p", "br", "strong", "b", "em", "i", "u", "ul", "ol", "li",
                    "h1", "h2", "h3", "h4", "h5", "h6", "blockquote", "a", "img")
            .allowUrlProtocols("https", "http")
            .allowAttributes("href").onElements("a")
            // 图片仅允许 https 协议的绝对地址
            .allowAttributes("src").matching((elementName, attributeName, value) ->
                    (value != null && value.trim().toLowerCase(Locale.ROOT).startsWith("https://")) ? value : null)
            .onElements("img")
            .allowAttributes("alt").onElements("img")
            .toFactory();

    /** HTML 标签匹配。 */
    private static final Pattern TAG = Pattern.compile("<[^>]*>");

    private AnnouncementHtmlSupport() {
    }

    /**
     * 清洗公告富文本：原文超长、清洗后为空均抛 COMMON_NOTIFY_ANNOUNCEMENT_CONTENT_INVALID。
     *
     * @param raw 原始富文本
     * @param maxLength 正文最大长度
     * @return 白名单清洗后的 HTML
     */
    public static String sanitize(String raw, int maxLength) {
        if (raw == null || raw.length() > maxLength) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_CONTENT_INVALID);
        }
        String sanitized;
        try {
            sanitized = POLICY.sanitize(raw);
        } catch (RuntimeException ex) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_CONTENT_INVALID);
        }
        if (sanitized == null || sanitized.isBlank()) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_CONTENT_INVALID);
        }
        return sanitized;
    }

    /**
     * 校验纯文本标题：非空、≤200 字符、不得包含 HTML 标签。
     *
     * @param title 原始标题
     * @return 去除首尾空白后的标题
     */
    public static String requirePlainTitle(String title) {
        if (title == null) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_CONTENT_INVALID);
        }
        String trimmed = title.trim();
        if (trimmed.isEmpty() || trimmed.length() > 200 || TAG.matcher(trimmed).find()) {
            throw new BizException(CommonErrorCode.COMMON_NOTIFY_ANNOUNCEMENT_CONTENT_INVALID);
        }
        return trimmed;
    }

    /**
     * 富文本转纯文本摘要：去标签、解码常见实体、压缩空白并按上限截断（超长追加省略号）。
     *
     * @param html 清洗后的 HTML
     * @param maxLength 摘要最大字符数
     * @return 纯文本摘要
     */
    public static String summary(String html, int maxLength) {
        if (html == null || html.isEmpty()) {
            return "";
        }
        String text = TAG.matcher(html).replaceAll("");
        text = text.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&");
        text = text.replaceAll("\\s+", " ").trim();
        if (text.length() <= maxLength) {
            return text;
        }
        return text.substring(0, maxLength) + "…";
    }
}
