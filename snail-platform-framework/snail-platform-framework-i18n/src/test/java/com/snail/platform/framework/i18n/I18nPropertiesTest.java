package com.snail.platform.framework.i18n;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class I18nPropertiesTest {

    @Test
    void shouldExposeDesignDefaults() {
        I18nProperties properties = new I18nProperties();

        properties.validate();

        assertThat(properties.getDefaultLocale()).isEqualTo(Locale.SIMPLIFIED_CHINESE);
        assertThat(properties.getFallbackLocale()).isEqualTo(Locale.SIMPLIFIED_CHINESE);
        assertThat(properties.resolvedSupportedLocales()).containsExactly(Locale.SIMPLIFIED_CHINESE, Locale.US);
        assertThat(properties.normalizedBasenames()).containsExactly("i18n/messages");
    }

    @Test
    void shouldNormalizeSupportedLocalesAndPreserveOrder() {
        I18nProperties properties = new I18nProperties();
        properties.setSupportedLocales(List.of(" en-us ", "zh-cn"));
        properties.setDefaultLocale(Locale.US);
        properties.setFallbackLocale(Locale.SIMPLIFIED_CHINESE);

        properties.validate();

        assertThat(properties.resolvedSupportedLocales()).containsExactly(Locale.US, Locale.SIMPLIFIED_CHINESE);
    }

    @Test
    void shouldRejectNullOrEmptySupportedLocalesWithPropertyName() {
        I18nProperties properties = new I18nProperties();
        properties.setSupportedLocales(null);
        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("snail.i18n.supported-locales")
                .hasMessageContaining("null");

        properties.setSupportedLocales(List.of());
        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("snail.i18n.supported-locales")
                .hasMessageContaining("[]");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "und", "root", "en_US", "not a tag", "zh--CN", "en-", "en US"})
    void shouldRejectInvalidSupportedLocaleTagAndReportValue(String invalidLocale) {
        I18nProperties properties = new I18nProperties();
        properties.setSupportedLocales(List.of(invalidLocale));

        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("snail.i18n.supported-locales")
                .hasMessageContaining(invalidLocale);
    }

    @Test
    void shouldRejectDuplicateSupportedLocaleAfterNormalization() {
        I18nProperties properties = new I18nProperties();
        properties.setSupportedLocales(List.of("zh-CN", "zh-cn"));

        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("snail.i18n.supported-locales")
                .hasMessageContaining("zh-cn")
                .hasMessageContaining("重复");
    }

    @Test
    void shouldRejectDefaultLocaleNotInSupportedLocales() {
        I18nProperties properties = new I18nProperties();
        properties.setSupportedLocales(List.of("zh-CN"));
        properties.setDefaultLocale(Locale.US);

        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("snail.i18n.default-locale")
                .hasMessageContaining("en-US");
    }

    @Test
    void shouldRejectFallbackLocaleNotInSupportedLocales() {
        I18nProperties properties = new I18nProperties();
        properties.setSupportedLocales(List.of("en-US"));
        properties.setDefaultLocale(Locale.US);
        properties.setFallbackLocale(Locale.SIMPLIFIED_CHINESE);

        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("snail.i18n.fallback-locale")
                .hasMessageContaining("zh-CN");
    }

    @Test
    void shouldRejectNullLocaleConfiguration() {
        I18nProperties properties = new I18nProperties();

        properties.setDefaultLocale(null);
        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("snail.i18n.default-locale")
                .hasMessageContaining("null");

        properties = new I18nProperties();
        properties.setFallbackLocale(null);
        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("snail.i18n.fallback-locale")
                .hasMessageContaining("null");
    }

    @Test
    void shouldParseTrimmedClasspathBasenamesInOrder() {
        I18nProperties properties = new I18nProperties();
        properties.setMessageBasename(" classpath:i18n/messages , classpath:i18n/business/messages ");

        properties.validate();

        assertThat(properties.normalizedBasenames())
                .containsExactly("i18n/messages", "i18n/business/messages");
    }

    @ParameterizedTest
    @ValueSource(strings = {"i18n/messages", "classpath:", "classpath:   ", "classpath:i18n/messages,",
            "classpath:i18n/messages,classpath:i18n/messages", "classpath:i18n/messages,,classpath:i18n/extra"})
    void shouldRejectInvalidMessageBasename(String invalidBasename) {
        I18nProperties properties = new I18nProperties();
        properties.setMessageBasename(invalidBasename);

        assertThatThrownBy(properties::validate)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("snail.i18n.message-basename");
    }

    @Test
    void shouldRejectNullOrBlankMessageBasename() {
        for (String invalidBasename : Arrays.asList(null, "", "   ")) {
            I18nProperties properties = new I18nProperties();
            properties.setMessageBasename(invalidBasename);

            assertThatThrownBy(properties::validate)
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("snail.i18n.message-basename");
        }
    }
}
