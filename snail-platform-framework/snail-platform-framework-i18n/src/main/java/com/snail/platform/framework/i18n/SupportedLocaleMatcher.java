package com.snail.platform.framework.i18n;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 语言标签规范化与 Locale 候选匹配。
 */
public final class SupportedLocaleMatcher {

    private final List<Locale> supportedLocales;
    private final Set<Locale> supportedLocaleSet;
    private final Locale fallbackLocale;

    /**
     * 创建匹配器，受支持语言与回退语言均须为规范化的有效 Locale。
     *
     * @param supportedLocales 按优先级排列的受支持 Locale
     * @param fallbackLocale 回退 Locale
     */
    public SupportedLocaleMatcher(List<Locale> supportedLocales, Locale fallbackLocale) {
        if (supportedLocales == null || supportedLocales.isEmpty()) {
            throw new IllegalArgumentException("supportedLocales 不能为空");
        }
        List<Locale> normalizedLocales = new ArrayList<>(supportedLocales.size());
        Set<Locale> seen = new HashSet<>();
        for (Locale supportedLocale : supportedLocales) {
            Locale normalized = requireValidLocale(supportedLocale, "supportedLocales");
            if (!seen.add(normalized)) {
                throw new IllegalArgumentException("supportedLocales 不能包含重复值「" + normalized.toLanguageTag() + "」");
            }
            normalizedLocales.add(normalized);
        }
        Locale normalizedFallback = requireValidLocale(fallbackLocale, "fallbackLocale");
        if (!seen.contains(normalizedFallback)) {
            throw new IllegalArgumentException(
                    "fallbackLocale「" + normalizedFallback.toLanguageTag() + "」必须包含在 supportedLocales 中");
        }
        this.supportedLocales = List.copyOf(normalizedLocales);
        this.supportedLocaleSet = Set.copyOf(seen);
        this.fallbackLocale = normalizedFallback;
    }

    /**
     * 将 BCP 47 语言标签严格规范化；不完整、无效或无法回读的标签将被拒绝。
     *
     * @param languageTag 原始语言标签
     * @return 规范化后的 Locale
     */
    public static Locale normalizeTag(String languageTag) {
        if (languageTag == null) {
            throw new IllegalArgumentException("语言标签不能为 null");
        }
        String trimmed = languageTag.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException("语言标签不能为空");
        }
        Locale parsed = Locale.forLanguageTag(trimmed);
        String language = parsed.getLanguage();
        if (language.isEmpty() || "und".equalsIgnoreCase(language) || "root".equalsIgnoreCase(language)) {
            throw new IllegalArgumentException("语言标签无法解析或为无效语言「" + languageTag + "」");
        }
        String canonicalTag = parsed.toLanguageTag();
        if (!canonicalTag.equalsIgnoreCase(trimmed)) {
            throw new IllegalArgumentException("语言标签不是合法的 BCP 47 标签「" + languageTag + "」");
        }
        Locale normalized = Locale.forLanguageTag(canonicalTag);
        if (!normalized.equals(parsed)) {
            throw new IllegalArgumentException("语言标签无法规范化回读「" + languageTag + "」");
        }
        return normalized;
    }

    /**
     * 规范化单个语言标签。
     *
     * @param languageTag 原始语言标签
     * @return 规范化后的 Locale
     */
    public Locale normalize(String languageTag) {
        return normalizeTag(languageTag);
    }

    /**
     * 按候选顺序匹配受支持 Locale：精确匹配、同语言同脚本、同语言，最终回退。
     *
     * @param candidates 按优先级排列的候选 Locale
     * @return 来自受支持列表的 Locale；无匹配时为 fallbackLocale
     */
    public Locale match(List<Locale> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return fallbackLocale;
        }
        for (Locale candidate : candidates) {
            Locale normalizedCandidate = requireValidLocale(candidate, "candidates");
            for (Locale supported : supportedLocales) {
                if (supported.equals(normalizedCandidate)) {
                    return supported;
                }
            }
            for (Locale supported : supportedLocales) {
                if (sameLanguageAndScript(supported, normalizedCandidate)) {
                    return supported;
                }
            }
            for (Locale supported : supportedLocales) {
                if (supported.getLanguage().equalsIgnoreCase(normalizedCandidate.getLanguage())) {
                    return supported;
                }
            }
        }
        return fallbackLocale;
    }

    /**
     * 获取受支持 Locale，顺序与配置一致。
     *
     * @return 不可变列表
     */
    public List<Locale> getSupportedLocales() {
        return supportedLocales;
    }

    /**
     * 获取回退 Locale。
     *
     * @return 回退 Locale
     */
    public Locale getFallbackLocale() {
        return fallbackLocale;
    }

    /**
     * 判断某个 Locale 是否属于受支持列表。
     *
     * @param locale 待检查的 Locale
     * @return 是否为受支持 Locale
     */
    public boolean isSupported(Locale locale) {
        return locale != null && supportedLocaleSet.contains(locale);
    }

    private static Locale requireValidLocale(Locale value, String parameterName) {
        if (value == null) {
            throw new IllegalArgumentException(parameterName + " 不能包含 null");
        }
        String canonicalTag = value.toLanguageTag();
        try {
            Locale normalized = normalizeTag(canonicalTag);
            if (!normalized.equals(value)) {
                throw new IllegalArgumentException("Locale 与规范化结果不一致");
            }
            return normalized;
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(
                    parameterName + " 包含无效的语言 Locale「" + canonicalTag + "」：" + ex.getMessage(), ex);
        }
    }

    private static boolean sameLanguageAndScript(Locale supported, Locale candidate) {
        return supported.getLanguage().equalsIgnoreCase(candidate.getLanguage())
                && supported.getScript().equalsIgnoreCase(candidate.getScript());
    }
}
