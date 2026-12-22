package com.snail.platform.framework.web.error;

import com.snail.platform.framework.core.constant.SnailHeaders;
import com.snail.platform.framework.core.error.ErrorCode;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.core.util.JsonUtils;
import com.snail.platform.framework.i18n.I18nMessageResolver;
import com.snail.platform.framework.i18n.I18nProperties;
import com.snail.platform.framework.i18n.SnailLocaleContext;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.http.MediaType;

/**
 * 统一错误写出器。
 *
 * <p>提供与 MVC 异常处理器一致的错误构造与写出能力：HTTP 状态、稳定错误码、
 * 按当前 Locale 本地化的 message、traceId 与 Content-Language 响应头。
 * 供 framework-security 的 AuthenticationEntryPoint/AccessDeniedHandler 复用，
 * 保证安全入口 401/403 响应与 MVC 异常响应结构一致；本类不负责认证、鉴权或权限判断。</p>
 */
public class SnailErrorWriter {

    /** 消息解析入口，缺 key 时按默认消息或 messageKey 兜底，不因缺 key 中断响应。 */
    private final I18nMessageResolver messageResolver;

    /** 国际化配置，提供 default-locale 兜底。 */
    private final I18nProperties i18nProperties;

    /**
     * 创建错误写出器。
     *
     * @param messageResolver 消息解析器
     * @param i18nProperties 国际化配置
     */
    public SnailErrorWriter(I18nMessageResolver messageResolver, I18nProperties i18nProperties) {
        this.messageResolver = messageResolver;
        this.i18nProperties = i18nProperties;
    }

    /**
     * 按错误码默认 HTTP 状态写出错误响应。
     *
     * @param response HTTP 响应
     * @param errorCode 错误码定义
     * @param args 消息占位参数
     * @throws IOException 写出失败
     */
    public void write(HttpServletResponse response, ErrorCode errorCode, Object... args) throws IOException {
        write(response, errorCode.defaultHttpStatus(), errorCode, args);
    }

    /**
     * 按指定 HTTP 状态写出错误响应。
     *
     * @param response HTTP 响应
     * @param status HTTP 状态码
     * @param errorCode 错误码定义
     * @param args 消息占位参数
     * @throws IOException 写出失败
     */
    public void write(HttpServletResponse response, int status, ErrorCode errorCode, Object... args) throws IOException {
        Locale locale = SnailLocaleContext.getOrDefault(i18nProperties.getDefaultLocale());
        String message = messageResolver.resolve(errorCode.messageKey(), locale, args);
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        // Content-Language 与 LocaleFilter 解析结果及 canonical BCP 47 标签保持一致
        response.setHeader(SnailHeaders.CONTENT_LANGUAGE, locale.toLanguageTag());
        ApiResponse<Void> body = ApiResponse.failure(errorCode, message);
        response.getWriter().write(JsonUtils.toJson(body));
    }
}
