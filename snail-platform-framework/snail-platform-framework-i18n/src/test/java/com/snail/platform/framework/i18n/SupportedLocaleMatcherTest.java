package com.snail.platform.framework.i18n;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SupportedLocaleMatcherTest {

    private static Locale locale(String tag) {
        return Locale.forLanguageTag(tag);
    }

    @Test
    void shouldNormalizeValidBcp47Tags() {
        assertThat(SupportedLocaleMatcher.normalizeTag(" zh-cn ")).isEqualTo(Locale.SIMPLIFIED_CHINESE);
        assertThat(SupportedLocaleMatcher.normalizeTag("EN-us")).isEqualTo(Locale.US);
        assertThat(SupportedLocaleMatcher.normalizeTag("zh-Hans-CN"))
                .isEqualTo(new Locale.Builder().setLanguage("zh").setScript("Hans").setRegion("CN").build());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "und", "root", "en_US", "not a tag", "zh--CN", "en-",
            "en US", "zh_CN", "123", "en-US-"})
    void shouldRejectInvalidLanguageTags(String invalidTag) {
        assertThatThrownBy(() -> SupportedLocaleMatcher.normalizeTag(invalidTag))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "und", "root", "en_US", "en-", "not a tag"})
    void shouldRejectInvalidSupportedLocaleConfiguration(String invalidTag) {
        assertThatThrownBy(() -> new SupportedLocaleMatcher(
                List.of(Locale.forLanguageTag(invalidTag)), Locale.SIMPLIFIED_CHINESE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("supportedLocales");
    }

    @Test
    void shouldRejectEmptyDuplicateOrIncompleteConstructorArguments() {
        assertThatThrownBy(() -> new SupportedLocaleMatcher(List.of(), Locale.SIMPLIFIED_CHINESE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("supportedLocales");
        assertThatThrownBy(() -> new SupportedLocaleMatcher(
                List.of(Locale.SIMPLIFIED_CHINESE, Locale.SIMPLIFIED_CHINESE), Locale.SIMPLIFIED_CHINESE))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("重复");
        assertThatThrownBy(() -> new SupportedLocaleMatcher(List.of(Locale.SIMPLIFIED_CHINESE), Locale.US))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("fallbackLocale");
        assertThatThrownBy(() -> new SupportedLocaleMatcher(List.of(Locale.SIMPLIFIED_CHINESE), null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("fallbackLocale");
    }

    @Test
    void shouldReturnFallbackForNullEmptyOrUnsupportedCandidates() {
        SupportedLocaleMatcher matcher = new SupportedLocaleMatcher(
                List.of(Locale.SIMPLIFIED_CHINESE, Locale.US), Locale.SIMPLIFIED_CHINESE);

        assertThat(matcher.match(null)).isEqualTo(Locale.SIMPLIFIED_CHINESE);
        assertThat(matcher.match(List.of())).isEqualTo(Locale.SIMPLIFIED_CHINESE);
        assertThat(matcher.match(List.of(Locale.FRANCE, locale("de-DE"))))
                .isEqualTo(Locale.SIMPLIFIED_CHINESE);
    }

    @Test
    void shouldMatchCandidatesInPriorityOrderWithExactAndLanguageFallbacks() {
        Locale simplifiedChina = locale("zh-Hans-CN");
        Locale traditionalTaiwan = locale("zh-Hant-TW");
        Locale simplifiedSingapore = locale("zh-Hans-SG");
        SupportedLocaleMatcher matcher = new SupportedLocaleMatcher(
                List.of(simplifiedChina, traditionalTaiwan, simplifiedSingapore, Locale.US), simplifiedChina);

        assertThat(matcher.match(List.of(Locale.US, simplifiedChina))).isEqualTo(Locale.US);
        assertThat(matcher.match(List.of(Locale.FRANCE, traditionalTaiwan))).isEqualTo(traditionalTaiwan);
        assertThat(matcher.match(List.of(simplifiedChina))).isEqualTo(simplifiedChina);
        assertThat(matcher.match(List.of(locale("zh-Hans-HK")))).isEqualTo(simplifiedChina);
        assertThat(matcher.match(List.of(locale("zh-Hans-SG")))).isEqualTo(simplifiedSingapore);
        assertThat(matcher.match(List.of(locale("zh-Hant-HK")))).isEqualTo(traditionalTaiwan);
        assertThat(matcher.match(List.of(locale("zh-SG")))).isEqualTo(simplifiedChina);
        assertThat(matcher.match(List.of(locale("en-GB")))).isEqualTo(Locale.US);
    }

    @Test
    void shouldUseSupportedConfigurationOrderForLanguageAndScriptFallback() {
        Locale simplifiedChina = locale("zh-Hans-CN");
        Locale simplifiedSingapore = locale("zh-Hans-SG");
        SupportedLocaleMatcher matcher = new SupportedLocaleMatcher(
                List.of(simplifiedSingapore, simplifiedChina), simplifiedSingapore);

        assertThat(matcher.match(List.of(locale("zh-Hans-HK")))).isEqualTo(simplifiedSingapore);
        assertThat(matcher.match(List.of(simplifiedChina))).isEqualTo(simplifiedChina);
    }

    @Test
    void shouldNotReturnCandidateOutsideSupportedLocales() {
        SupportedLocaleMatcher matcher = new SupportedLocaleMatcher(
                List.of(Locale.SIMPLIFIED_CHINESE), Locale.SIMPLIFIED_CHINESE);

        Locale result = matcher.match(List.of(Locale.US));

        assertThat(result).isEqualTo(Locale.SIMPLIFIED_CHINESE);
        assertThat(matcher.getSupportedLocales()).containsOnly(Locale.SIMPLIFIED_CHINESE);
        assertThat(matcher.getSupportedLocales()).isUnmodifiable();
    }

    @ParameterizedTest
    @ValueSource(strings = {"und", "root"})
    void shouldRejectInvalidCandidateLocaleObject(String invalidTag) {
        SupportedLocaleMatcher matcher = new SupportedLocaleMatcher(
                List.of(Locale.SIMPLIFIED_CHINESE), Locale.SIMPLIFIED_CHINESE);
        Locale invalidLocale = Locale.forLanguageTag(invalidTag);

        assertThatThrownBy(() -> matcher.match(List.of(invalidLocale)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldRejectNullCandidate() {
        SupportedLocaleMatcher matcher = new SupportedLocaleMatcher(
                List.of(Locale.SIMPLIFIED_CHINESE), Locale.SIMPLIFIED_CHINESE);

        assertThatThrownBy(() -> matcher.match(Arrays.asList((Locale) null)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
