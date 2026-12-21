package com.snail.platform.framework.i18n;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 国际化统一配置（snail.i18n.*）。
 */
@ConfigurationProperties(prefix = "snail.i18n")
public class I18nProperties {

    private Locale defaultLocale = Locale.SIMPLIFIED_CHINESE;
    private List<String> supportedLocales = new ArrayList<>(List.of("zh-CN", "en-US"));
    private Locale fallbackLocale = Locale.SIMPLIFIED_CHINESE;
    private String messageBasename = "classpath:i18n/messages";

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

    public List<Locale> resolvedSupportedLocales() {
        return supportedLocales.stream().map(Locale::forLanguageTag).toList();
    }

    public String[] normalizedBasenames() {
        return List.of(messageBasename.split(",")).stream()
                .map(String::trim)
                .map(name -> name.startsWith("classpath:") ? name.substring("classpath:".length()) : name)
                .toArray(String[]::new);
    }
}
