package com.snail.platform.framework.web.i18n;

import com.snail.platform.framework.i18n.I18nProperties;
import com.snail.platform.framework.i18n.SnailLocaleContext;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Locale;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.SimpleLocaleContext;
import org.springframework.web.servlet.LocaleContextResolver;

/**
 * MVC LocaleResolver 桥接。
 *
 * <p>使 DispatcherServlet 沿用 {@link LocaleFilter} 已解析并写入
 * {@link SnailLocaleContext} 的 Locale，避免默认解析器（AcceptHeaderLocaleResolver）
 * 再次解析请求头并覆盖 LocaleContextHolder；本类不维护第二套 Locale 状态。</p>
 */
public class SnailLocaleContextResolver implements LocaleContextResolver {

    /** 国际化配置，提供 default-locale 兜底（如静态资源请求等过滤器未运行的场景）。 */
    private final I18nProperties properties;

    /**
     * 创建桥接解析器。
     *
     * @param properties 国际化配置
     */
    public SnailLocaleContextResolver(I18nProperties properties) {
        this.properties = properties;
    }

    /**
     * 读取 LocaleFilter 已写入的 Locale；未设置时回退 default-locale。
     */
    @Override
    public LocaleContext resolveLocaleContext(HttpServletRequest request) {
        Locale locale = SnailLocaleContext.get();
        return new SimpleLocaleContext(locale != null ? locale : properties.getDefaultLocale());
    }

    /**
     * 显式 Locale 切换委托 SnailLocaleContext，保持唯一事实源。
     */
    @Override
    public void setLocaleContext(HttpServletRequest request, HttpServletResponse response, LocaleContext localeContext) {
        SnailLocaleContext.set(localeContext != null ? localeContext.getLocale() : null);
    }
}
