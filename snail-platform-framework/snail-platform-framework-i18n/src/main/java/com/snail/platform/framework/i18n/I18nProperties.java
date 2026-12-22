package com.snail.platform.framework.i18n;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;

/**
 * 国际化统一配置（snail.i18n.*）。
 */
@ConfigurationProperties(prefix = "snail.i18n")
public class I18nProperties implements InitializingBean, EnvironmentAware {

    private static final String SUPPORTED_LOCALES_PROPERTY = "snail.i18n.supported-locales";
    private static final String DEFAULT_LOCALE_PROPERTY = "snail.i18n.default-locale";
    private static final String FALLBACK_LOCALE_PROPERTY = "snail.i18n.fallback-locale";
    private static final String MESSAGE_BASENAME_PROPERTY = "snail.i18n.message-basename";

    private Locale defaultLocale = Locale.SIMPLIFIED_CHINESE;
    private List<String> supportedLocales = new ArrayList<>(List.of("zh-CN", "en-US"));
    private Locale fallbackLocale = Locale.SIMPLIFIED_CHINESE;
    private String messageBasename = "classpath:i18n/messages";
    private Environment environment;

    public Locale getDefaultLocale() {
        return defaultLocale;
    }

    public void setDefaultLocale(Locale defaultLocale) {
        this.defaultLocale = defaultLocale;
    }

    public List<String> getSupportedLocales() {
        return supportedLocales;
    }

    public void setSupportedLocales(List<String> supportedLocales) {
        this.supportedLocales = supportedLocales;
    }

    public Locale getFallbackLocale() {
        return fallbackLocale;
    }

    public void setFallbackLocale(Locale fallbackLocale) {
        this.fallbackLocale = fallbackLocale;
    }

    public String getMessageBasename() {
        return messageBasename;
    }

    public void setMessageBasename(String messageBasename) {
        this.messageBasename = messageBasename;
    }

    /**
     * 保存环境，用于在绑定后复核 Locale 配置的原始文本，避免宽松转换掩盖非法标签。
     *
     * @param environment Spring 环境
     */
    @Override
    public void setEnvironment(Environment environment) {
        this.environment = environment;
    }

    /**
     * 配置绑定完成后校验国际化配置。
     */
    @Override
    public void afterPropertiesSet() {
        validate();
    }

    /**
     * 校验配置项并确保错误信息包含属性名与非法值。
     */
    public void validate() {
        List<Locale> normalizedSupportedLocales = normalizeSupportedLocales();
        validateRawLocale(DEFAULT_LOCALE_PROPERTY);
        validateRawLocale(FALLBACK_LOCALE_PROPERTY);
        ensureSupported(DEFAULT_LOCALE_PROPERTY, defaultLocale, normalizedSupportedLocales);
        ensureSupported(FALLBACK_LOCALE_PROPERTY, fallbackLocale, normalizedSupportedLocales);
        resolveBasenames();
    }

    /**
     * 获取规范化后的受支持 Locale，顺序与配置一致。
     *
     * @return 不可变的受支持 Locale 列表
     */
    public List<Locale> resolvedSupportedLocales() {
        return List.copyOf(normalizeSupportedLocales());
    }

    /**
     * 获取去除 classpath: 前缀后的消息资源 basename。
     *
     * @return 消息资源 basename 数组
     */
    public String[] normalizedBasenames() {
        return resolveBasenames().toArray(new String[0]);
    }

    private List<Locale> normalizeSupportedLocales() {
        if (supportedLocales == null || supportedLocales.isEmpty()) {
            throw invalidValue(SUPPORTED_LOCALES_PROPERTY, supportedLocales, "不能为空");
        }
        List<Locale> normalized = new ArrayList<>(supportedLocales.size());
        Set<Locale> seen = new HashSet<>();
        for (String rawLocale : supportedLocales) {
            Locale locale;
            try {
                locale = SupportedLocaleMatcher.normalizeTag(rawLocale);
            } catch (IllegalArgumentException ex) {
                throw invalidValue(SUPPORTED_LOCALES_PROPERTY, rawLocale, ex.getMessage());
            }
            if (!seen.add(locale)) {
                throw invalidValue(SUPPORTED_LOCALES_PROPERTY, rawLocale, "规范化后与其他项重复");
            }
            normalized.add(locale);
        }
        return normalized;
    }

    private void validateRawLocale(String propertyName) {
        if (environment == null) {
            return;
        }
        String rawLocale = environment.getProperty(propertyName);
        if (rawLocale == null) {
            return;
        }
        try {
            SupportedLocaleMatcher.normalizeTag(rawLocale);
        } catch (IllegalArgumentException ex) {
            throw invalidValue(propertyName, rawLocale, ex.getMessage());
        }
    }

    private void ensureSupported(String propertyName, Locale configuredLocale, List<Locale> supported) {
        if (configuredLocale == null) {
            throw invalidValue(propertyName, null, "不能为空");
        }
        Locale normalized;
        try {
            String canonicalTag = configuredLocale.toLanguageTag();
            normalized = SupportedLocaleMatcher.normalizeTag(canonicalTag);
            if (!normalized.equals(configuredLocale)) {
                throw new IllegalArgumentException("Locale 无法规范化回读");
            }
        } catch (IllegalArgumentException ex) {
            throw invalidValue(propertyName, configuredLocale.toLanguageTag(), ex.getMessage());
        }
        if (!supported.contains(normalized)) {
            throw invalidValue(propertyName, normalized.toLanguageTag(),
                    "必须包含在 " + SUPPORTED_LOCALES_PROPERTY + " 中");
        }
    }

    private List<String> resolveBasenames() {
        if (messageBasename == null || messageBasename.isBlank()) {
            throw invalidValue(MESSAGE_BASENAME_PROPERTY, messageBasename, "不能为空");
        }
        List<String> basenames = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (String rawItem : messageBasename.split(",", -1)) {
            String item = rawItem.trim();
            if (item.isEmpty()) {
                throw invalidValue(MESSAGE_BASENAME_PROPERTY, rawItem, "不能包含空项");
            }
            if (!item.startsWith("classpath:")) {
                throw invalidValue(MESSAGE_BASENAME_PROPERTY, rawItem, "必须使用 classpath: 前缀");
            }
            String basename = item.substring("classpath:".length()).trim();
            if (basename.isEmpty()) {
                throw invalidValue(MESSAGE_BASENAME_PROPERTY, rawItem, "basename 不能为空");
            }
            if (!seen.add(basename)) {
                throw invalidValue(MESSAGE_BASENAME_PROPERTY, rawItem, "basename 重复");
            }
            basenames.add(basename);
        }
        return basenames;
    }

    private static IllegalArgumentException invalidValue(String propertyName, Object value, String reason) {
        String displayedValue = value == null ? "null" : "「" + value + "」";
        return new IllegalArgumentException(
                "配置项 " + propertyName + " 的值 " + displayedValue + " 非法：" + reason);
    }
}
