package com.snail.platform.framework.i18n;

import java.util.Locale;
import org.springframework.context.i18n.LocaleContext;
import org.springframework.context.i18n.LocaleContextHolder;

/**
 * Locale 上下文统一门面，读写均委托 Spring LocaleContextHolder。
 */
public final class SnailLocaleContext {

    private SnailLocaleContext() {
    }

    /**
     * 获取当前线程 Locale，没有设置上下文时返回 null。
     *
     * @return 当前 Locale，或 null
     */
    public static Locale get() {
        LocaleContext context = LocaleContextHolder.getLocaleContext();
        return context != null ? context.getLocale() : null;
    }

    /**
     * 获取当前 Locale，无上下文时返回指定默认值。
     *
     * @param defaultLocale 无上下文时使用的 Locale
     * @return 当前 Locale 或默认值
     */
    public static Locale getOrDefault(Locale defaultLocale) {
        Locale locale = get();
        return locale != null ? locale : defaultLocale;
    }

    /**
     * 将 Locale 写入 Spring 上下文，传入 null 时清理上下文。
     *
     * @param locale 目标 Locale
     */
    public static void set(Locale locale) {
        if (locale == null) {
            LocaleContextHolder.resetLocaleContext();
            return;
        }
        LocaleContextHolder.setLocale(locale);
    }

    /**
     * 清理当前线程的 Spring Locale 上下文。
     */
    public static void clear() {
        LocaleContextHolder.resetLocaleContext();
    }
}
