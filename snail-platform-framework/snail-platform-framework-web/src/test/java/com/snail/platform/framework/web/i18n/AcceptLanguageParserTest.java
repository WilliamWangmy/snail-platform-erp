package com.snail.platform.framework.web.i18n;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class AcceptLanguageParserTest {

    private final AcceptLanguageParser parser = new AcceptLanguageParser();

    @Test
    void shouldReturnEmptyResultForMissingOrBlankHeader() {
        for (String header : new String[]{null, "", "   ", ","}) {
            AcceptLanguageParser.ParsedAcceptLanguage parsed = parser.parse(header);
            assertThat(parsed.candidates()).isEmpty();
            assertThat(parsed.acceptsWildcard()).isFalse();
        }
    }

    @Test
    void shouldParseSingleCandidateWithDefaultWeight() {
        AcceptLanguageParser.ParsedAcceptLanguage parsed = parser.parse("zh-CN");
        assertThat(parsed.candidates()).containsExactly(Locale.SIMPLIFIED_CHINESE);
        assertThat(parsed.acceptsWildcard()).isFalse();
    }

    @Test
    void shouldSortCandidatesByWeightDescendingAndKeepOrderForEqualWeight() {
        AcceptLanguageParser.ParsedAcceptLanguage parsed = parser.parse("en-US;q=0.5, zh-CN, fr;q=0.8");
        assertThat(parsed.candidates()).containsExactly(
                Locale.SIMPLIFIED_CHINESE, Locale.FRENCH, Locale.US);
    }

    @Test
    void shouldKeepOriginalOrderForEqualWeights() {
        AcceptLanguageParser.ParsedAcceptLanguage parsed = parser.parse("fr-FR, en-US");
        assertThat(parsed.candidates()).containsExactly(Locale.FRANCE, Locale.US);
    }

    @Test
    void shouldDropZeroWeightCandidates() {
        AcceptLanguageParser.ParsedAcceptLanguage parsed = parser.parse("zh-CN;q=0, en-US;q=0.0");
        assertThat(parsed.candidates()).isEmpty();
        assertThat(parsed.acceptsWildcard()).isFalse();
    }

    @Test
    void shouldTreatWildcardAsAcceptingDefaultLanguageWithoutCandidate() {
        AcceptLanguageParser.ParsedAcceptLanguage parsed = parser.parse("*;q=0.5");
        assertThat(parsed.candidates()).isEmpty();
        assertThat(parsed.acceptsWildcard()).isTrue();
    }

    @Test
    void shouldIgnoreInvalidItemsInsteadOfTreatingThemAsExplicitUnsupported() {
        // 畸形标签、非法 q 值整项忽略；合法项保留
        AcceptLanguageParser.ParsedAcceptLanguage parsed = parser.parse("zh_CN, en-US;q=abc, fr;q=1.5, de;q=0.1234, ja");
        assertThat(parsed.candidates()).containsExactly(Locale.JAPANESE);
    }

    @Test
    void shouldRejectOutOfRangeAndMalformedQValues() {
        assertThat(parser.parse("zh-CN;q=-0.1").candidates()).isEmpty();
        assertThat(parser.parse("zh-CN;q=1.001").candidates()).isEmpty();
        assertThat(parser.parse("zh-CN;q=").candidates()).isEmpty();
        assertThat(parser.parse("zh-CN;q").candidates()).isEmpty();
    }

    @Test
    void shouldAcceptBoundaryQValues() {
        assertThat(parser.parse("zh-CN;q=1").candidates()).containsExactly(Locale.SIMPLIFIED_CHINESE);
        assertThat(parser.parse("zh-CN;q=1.000").candidates()).containsExactly(Locale.SIMPLIFIED_CHINESE);
        assertThat(parser.parse("zh-CN;q=0.999").candidates()).containsExactly(Locale.SIMPLIFIED_CHINESE);
    }

    @Test
    void shouldCanonicalizeTagCase() {
        AcceptLanguageParser.ParsedAcceptLanguage parsed = parser.parse("zh-cn, EN-us");
        assertThat(parsed.candidates()).containsExactly(Locale.SIMPLIFIED_CHINESE, Locale.US);
    }

    @Test
    void shouldIgnoreUnknownParametersButKeepCandidate() {
        AcceptLanguageParser.ParsedAcceptLanguage parsed = parser.parse("zh-CN;foo=bar, en-US");
        assertThat(parsed.candidates()).containsExactly(Locale.SIMPLIFIED_CHINESE, Locale.US);
    }

    @Test
    void shouldRejectDuplicateQParameter() {
        assertThat(parser.parse("zh-CN;q=0.5;q=0.6, en-US").candidates()).containsExactly(Locale.US);
    }

    @Test
    void shouldIgnoreTagsWithoutValidLanguage() {
        // 无有效 language 的标签（纯数字、连字符、空标签）均忽略
        assertThat(parser.parse("123, ----, zh-").candidates()).isEmpty();
        assertThat(parser.parse("zh-CN").candidates()).containsExactly(Locale.SIMPLIFIED_CHINESE);
    }

    @Test
    void shouldKeepDuplicatesInOriginalOrder() {
        AcceptLanguageParser.ParsedAcceptLanguage parsed = parser.parse("zh-CN, zh-CN");
        assertThat(parsed.candidates()).containsExactly(Locale.SIMPLIFIED_CHINESE, Locale.SIMPLIFIED_CHINESE);
        assertThat(parsed.candidates().get(0)).isEqualTo(parsed.candidates().get(1));
    }

    @Test
    void shouldProduceImmutableResult() {
        AcceptLanguageParser.ParsedAcceptLanguage parsed = parser.parse("zh-CN");
        List<Locale> candidates = parsed.candidates();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> candidates.add(Locale.US))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
