package com.snail.platform.framework.observability.logging;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SensitiveDataMaskerTest {

    private final SensitiveDataMasker masker = new SensitiveDataMasker(true);

    @ParameterizedTest
    @ValueSource(strings = {"password", "passwd", "userPassword", "PASSWORD", "clientSecret", "secret",
            "token", "accessToken", "access_token", "refresh-token", "X-Auth-Token", "authorization",
            "Authorization", "cookie", "Cookie", "Set-Cookie", "set_cookie"})
    void shouldMaskSensitiveKeysInAllCommonSpellings(String key) {
        String masked = masker.mask(key, "raw-sensitive-value");

        assertThat(masked).isEqualTo(SensitiveDataMasker.MASK);
        assertThat(masked).doesNotContain("raw-sensitive-value");
    }

    @ParameterizedTest
    @ValueSource(strings = {"tokenCount", "passwordPolicy", "secretary", "author", "username", "description",
            "traceId", "orderId"})
    void shouldNotTreatUnrelatedKeysAsSensitive(String key) {
        assertThat(masker.mask(key, "plain-value")).isEqualTo("plain-value");
    }

    @Test
    void shouldKeepNullAndEmptyValuesAsIs() {
        assertThat(masker.mask("password", null)).isNull();
        assertThat(masker.mask("password", "")).isEmpty();
        assertThat(masker.mask(null, null)).isNull();
        assertThat(masker.mask(null, "")).isEmpty();
        assertThat(masker.mask(" ", "plain-value")).isEqualTo("plain-value");
    }

    @Test
    void shouldMaskIdCardNumbersIncludingXCheckDigit() {
        String idCard = "11010119900307123X";

        assertThat(masker.mask("idCardNo", idCard)).isEqualTo("**************123X");
        assertThat(masker.mask(null, "11010119900307123x")).isEqualTo("**************123x");
        assertThat(masker.mask("note", "证件号11010119900307123X请核对"))
                .isEqualTo("证件号**************123X请核对");
    }

    @Test
    void shouldMaskLegacyFifteenDigitIdCards() {
        assertThat(masker.mask("idCard", "110101900307123")).isEqualTo("***********7123");
    }

    @Test
    void shouldNotMaskNumbersThatDoNotLookLikeIdCardsOrBankCards() {
        assertThat(masker.mask("remark", "order-123")).isEqualTo("order-123");
        assertThat(masker.mask("phone", "13800138000")).isEqualTo("13800138000");
        assertThat(masker.mask("sequence", "123456789012345")).isEqualTo("123456789012345");
        assertThat(masker.mask("date", "2026-12-25")).isEqualTo("2026-12-25");
    }

    @Test
    void shouldMaskBankCardNumbersWithOrWithoutSeparators() {
        assertThat(masker.mask("cardNo", "6222021234567890123")).isEqualTo("***************0123");
        assertThat(masker.mask("cardNo", "6222 0212 3456 7890")).isEqualTo("**** **** **** 7890");
        assertThat(masker.mask("cardNo", "6222-0212-3456-7890-123")).isEqualTo("****-****-****-***0-123");
        assertThat(masker.mask("remark", "卡号6222021234567890123已冻结"))
                .isEqualTo("卡号***************0123已冻结");
    }

    @Test
    void shouldMaskBothIdCardAndBankCardInOneValue() {
        String masked = masker.mask("message", "身份证11010119900307123X，卡号6222021234567890123");

        assertThat(masked).isEqualTo("身份证**************123X，卡号***************0123");
        assertThat(masked).doesNotContain("11010119900307123X", "6222021234567890123");
    }

    @Test
    void shouldOmitMatchedContentInOmitMode() {
        SensitiveDataMasker omitting = masker.withMode(SensitiveDataMasker.Mode.OMIT);

        assertThat(omitting.mask("password", "raw-secret")).isNull();
        assertThat(omitting.mask("cardNo", "6222021234567890123")).isNull();
        assertThat(omitting.mask("remark", "plain")).isEqualTo("plain");
        assertThat(omitting.mask("password", "")).isEmpty();
        assertThat(omitting.mask("password", null)).isNull();
        assertThat(masker.mask("password", "raw-secret")).isEqualTo(SensitiveDataMasker.MASK);
    }

    @Test
    void shouldReturnOriginalValuesWhenDisabled() {
        SensitiveDataMasker disabled = new SensitiveDataMasker(false);

        assertThat(disabled.isEnabled()).isFalse();
        assertThat(disabled.mask("password", "raw-secret")).isEqualTo("raw-secret");
        assertThat(disabled.mask("cardNo", "6222021234567890123")).isEqualTo("6222021234567890123");
        assertThat(disabled.mask("password", null)).isNull();
    }

    @Test
    void shouldSupportBusinessExtraKeysWithoutChangingOriginalInstance() {
        SensitiveDataMasker extended = masker.withExtraSensitiveKeys(
                Arrays.asList("idCardNo", " x-custom-secret ", "", "   ", null));

        assertThat(extended.mask("idCardNo", "abc")).isEqualTo(SensitiveDataMasker.MASK);
        assertThat(extended.mask("xCustomSecret", "abc")).isEqualTo(SensitiveDataMasker.MASK);
        assertThat(extended.mask("X-Custom-Secret", "abc")).isEqualTo(SensitiveDataMasker.MASK);
        assertThat(extended.mask("custom", "abc")).isEqualTo("abc");
        assertThat(extended.isEnabled()).isTrue();
        assertThat(masker.mask("idCardNo", "abc")).isEqualTo("abc");
        assertThat(masker.withMode(SensitiveDataMasker.Mode.OMIT).isEnabled()).isTrue();
    }

    @Test
    void shouldAcceptExtraKeysFromConstructor() {
        SensitiveDataMasker extended = new SensitiveDataMasker(false, List.of("pin"), SensitiveDataMasker.Mode.OMIT);

        assertThat(extended.isEnabled()).isFalse();
        assertThat(extended.mask("pin", "1234")).isEqualTo("1234");
        assertThat(new SensitiveDataMasker(true, List.of("pin"), SensitiveDataMasker.Mode.OMIT)
                .mask("pin", "1234")).isNull();
    }
}
