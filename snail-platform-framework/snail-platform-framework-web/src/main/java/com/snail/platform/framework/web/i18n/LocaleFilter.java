package com.snail.platform.framework.web.i18n;

import com.snail.platform.framework.i18n.I18nProperties;
import com.snail.platform.framework.i18n.SnailLocaleContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Locale;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 解析 Accept-Language 并写入线程级 Locale 上下文。
 */
public class LocaleFilter extends OncePerRequestFilter {

    private final I18nProperties properties;

    public LocaleFilter(I18nProperties properties) {
        this.properties = properties;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        Locale locale = resolveLocale(request.getHeader(HttpHeaders.ACCEPT_LANGUAGE));
        SnailLocaleContext.set(locale);
        try {
            filterChain.doFilter(request, response);
        } finally {
            SnailLocaleContext.clear();
        }
    }

    Locale resolveLocale(String acceptLanguage) {
        if (acceptLanguage == null || acceptLanguage.isBlank()) {
            return properties.getFallbackLocale();
        }
        for (String part : acceptLanguage.split(",")) {
            String tag = part.split(";")[0].trim();
            if (tag.isEmpty() || "*".equals(tag)) {
                continue;
            }
            Locale requested = Locale.forLanguageTag(tag);
            for (Locale supported : properties.resolvedSupportedLocales()) {
                if (supported.equals(requested)
                        || supported.getLanguage().equalsIgnoreCase(requested.getLanguage())) {
                    return supported;
                }
            }
        }
        return properties.getFallbackLocale();
    }
}
