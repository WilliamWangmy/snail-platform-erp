package com.snail.erp.common.application.notify;

import com.snail.erp.common.config.CommonProperties;
import com.snail.platform.framework.core.error.BizException;
import java.util.List;
import java.util.Locale;

/**
 * 通知多语言辅助：locale 规范化、支持性校验与精确→语言主标签→默认语言回退。
 */
public final class NotifyLocaleSupport {

    private NotifyLocaleSupport() {
    }

    /**
     * 规范化并校验 locale 属于配置的 supportedLocales（大小写不敏感，返回配置中的规范值）；空时返回默认 locale。
     *
     * @param locale 请求 locale
     * @param notify 通知配置
     * @return 规范 locale
     * @throws BizException 不支持时抛框架 VALIDATION_ERROR
     */
    public static String requireSupported(String locale, CommonProperties.Notify notify) {
        if (locale == null || locale.isBlank()) {
            return notify.getDefaultLocale();
        }
        String trimmed = locale.trim();
        for (String supported : notify.getSupportedLocales()) {
            if (supported.equalsIgnoreCase(trimmed) || supported.equalsIgnoreCase(trimmed.replace('_', '-'))) {
                return supported;
            }
        }
        throw new BizException(com.snail.platform.framework.core.error.CommonErrorCode.VALIDATION_ERROR, "locale");
    }

    /**
     * 解析发送请求的 locale：支持则取规范值，否则按语言主标签匹配，再不支持则回退默认 locale。
     *
     * @param requested 请求 locale，可为空
     * @param notify 通知配置
     * @return 可用的规范 locale
     */
    public static String resolveRequestLocale(String requested, CommonProperties.Notify notify) {
        if (requested == null || requested.isBlank()) {
            return notify.getDefaultLocale();
        }
        String trimmed = requested.trim().replace('_', '-');
        String exact = findIgnoreCase(notify.getSupportedLocales(), trimmed);
        if (exact != null) {
            return exact;
        }
        String primary = primaryLanguage(trimmed);
        for (String supported : notify.getSupportedLocales()) {
            if (primary.equalsIgnoreCase(primaryLanguage(supported))) {
                return supported;
            }
        }
        return notify.getDefaultLocale();
    }

    /**
     * 内容 locale 回退：精确匹配→语言主标签→defaultLocale。
     *
     * @param available 可用内容 locale 列表
     * @param requested 期望 locale
     * @param defaultLocale 默认 locale
     * @return 命中的可用 locale；都不命中返回 null
     */
    public static String resolveContentLocale(List<String> available, String requested, String defaultLocale) {
        if (available == null || available.isEmpty()) {
            return null;
        }
        if (requested != null && !requested.isBlank()) {
            String exact = findIgnoreCase(available, requested.trim());
            if (exact != null) {
                return exact;
            }
            String primary = primaryLanguage(requested);
            for (String item : available) {
                if (primary.equalsIgnoreCase(primaryLanguage(item))) {
                    return item;
                }
            }
        }
        return findIgnoreCase(available, defaultLocale);
    }

    /**
     * 在列表中按忽略大小写查找。
     *
     * @param values 候选列表
     * @param target 目标值
     * @return 命中的规范值或 null
     */
    private static String findIgnoreCase(List<String> values, String target) {
        if (target == null) {
            return null;
        }
        for (String value : values) {
            if (value != null && value.equalsIgnoreCase(target)) {
                return value;
            }
        }
        return null;
    }

    /**
     * 提取语言主标签（如 zh-CN → zh）。
     *
     * @param locale locale
     * @return 小写语言主标签
     */
    private static String primaryLanguage(String locale) {
        if (locale == null) {
            return "";
        }
        String normalized = locale.trim().replace('_', '-');
        int idx = normalized.indexOf('-');
        String primary = idx > 0 ? normalized.substring(0, idx) : normalized;
        return primary.toLowerCase(Locale.ROOT);
    }
}
