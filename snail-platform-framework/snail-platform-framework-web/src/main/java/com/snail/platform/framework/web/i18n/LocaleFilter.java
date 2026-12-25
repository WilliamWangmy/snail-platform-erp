package com.snail.platform.framework.web.i18n;

import com.snail.platform.framework.core.constant.SnailHeaders;
import com.snail.platform.framework.i18n.I18nProperties;
import com.snail.platform.framework.i18n.SnailLocaleContext;
import com.snail.platform.framework.i18n.SupportedLocaleMatcher;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Enumeration;
import java.util.Locale;
import java.util.StringJoiner;
import org.springframework.http.HttpMethod;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 语言协商过滤器。
 *
 * <p>本期唯一 HTTP 语言来源为 Accept-Language：解析 q 权重候选后交给
 * {@link SupportedLocaleMatcher} 匹配受支持语言，结果经 {@link SnailLocaleContext#set(Locale)}
 * 单次写入（与 Spring MVC/Validation 共用 LocaleContextHolder），并在响应头
 * Content-Language 写入 canonical BCP 47 标签。</p>
 *
 * <p>规则约定：</p>
 * <ul>
 * <li>没有 Accept-Language、请求头为空白或没有有效显式候选时使用 default-locale；</li>
 * <li>存在显式候选但均无法匹配 supported-locales 时使用 fallback-locale；</li>
 * <li>非法项忽略，不得把非法项当成显式不支持的语言；通配符表示接受默认语言；</li>
 * <li>多条 Accept-Language 请求头等价于逗号连接后的单值参与解析；</li>
 * <li>OPTIONS 预检请求跳过语言解析，但所有退出路径均保证上下文清理；</li>
 * <li>ERROR/ASYNC 派发同样参与协商与清理，与 FilterRegistrationBean 的派发类型注册保持一致。</li>
 * </ul>
 *
 * <p>过滤器须早于 Security 过滤链，顺序由 {@code WebFilterOrder} 固定。</p>
 */
public class LocaleFilter extends OncePerRequestFilter {

    /** 国际化配置，提供 default-locale。 */
    private final I18nProperties properties;

    /** 受支持语言匹配器，返回值必须来自 supported-locales。 */
    private final SupportedLocaleMatcher localeMatcher;

    /** Accept-Language 解析器。 */
    private final AcceptLanguageParser acceptLanguageParser;

    /**
     * 创建语言协商过滤器。
     *
     * @param properties 国际化配置
     * @param localeMatcher 受支持语言匹配器
     * @param acceptLanguageParser Accept-Language 解析器
     */
    public LocaleFilter(I18nProperties properties, SupportedLocaleMatcher localeMatcher,
                        AcceptLanguageParser acceptLanguageParser) {
        this.properties = properties;
        this.localeMatcher = localeMatcher;
        this.acceptLanguageParser = acceptLanguageParser;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        try {
            // OPTIONS 预检跳过语言解析，仅透传请求；上下文清理由 finally 统一保证
            if (!HttpMethod.OPTIONS.matches(request.getMethod())) {
                Locale locale = resolveLocale(request);
                SnailLocaleContext.set(locale);
                response.setHeader(SnailHeaders.CONTENT_LANGUAGE, locale.toLanguageTag());
            }
            filterChain.doFilter(request, response);
        } finally {
            // 正常与异常退出路径均清理，避免线程复用污染
            SnailLocaleContext.clear();
        }
    }

    /**
     * ERROR 派发同样需要请求语言（错误响应 Content-Language 与消息本地化）。
     */
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    /**
     * ASYNC 派发渲染响应时同样需要请求语言。
     */
    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    /**
     * 合并全部 Accept-Language 请求头（多条请求头等价于逗号连接）后协商 Locale。
     */
    Locale resolveLocale(HttpServletRequest request) {
        Enumeration<String> headers = request.getHeaders(SnailHeaders.ACCEPT_LANGUAGE);
        if (headers == null) {
            return resolveLocale((String) null);
        }
        StringJoiner joined = new StringJoiner(",");
        while (headers.hasMoreElements()) {
            String value = headers.nextElement();
            if (value != null) {
                joined.add(value);
            }
        }
        return resolveLocale(joined.toString());
    }

    /**
     * 解析请求 Locale：无有效显式候选时使用 default-locale，显式候选均不支持时由匹配器回退 fallback-locale。
     *
     * @param acceptLanguageHeader 原始 Accept-Language 请求头
     * @return 来自 supported-locales 的 Locale
     */
    Locale resolveLocale(String acceptLanguageHeader) {
        AcceptLanguageParser.ParsedAcceptLanguage parsed = acceptLanguageParser.parse(acceptLanguageHeader);
        if (parsed.candidates().isEmpty()) {
            // 缺失、空白、仅通配符或无有效显式候选：通配符表示接受默认语言
            return properties.getDefaultLocale();
        }
        // 按权重顺序匹配；全部未命中时匹配器返回 fallback-locale
        return localeMatcher.match(parsed.candidates());
    }
}
