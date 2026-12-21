package com.snail.platform.framework.i18n;

import java.util.Locale;

/**
 * 线程级 Locale 上下文，由请求入口写入并在请求结束时清理。
 */
public final class SnailLocaleContext {

    private static final ThreadLocal<Locale> CURRENT = new ThreadLocal<>();

    private SnailLocaleContext() {
    }

    public static Locale get() {
        return CURRENT.get();
    }

    public static Locale getOrDefault(Locale defaultLocale) {
        Locale locale = CURRENT.get();
        return locale != null ? locale : defaultLocale;
    }

    public static void set(Locale locale) {
        CURRENT.set(locale);
    }

    public static void clear() {
        CURRENT.remove();
    }
}
