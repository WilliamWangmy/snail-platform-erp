package com.snail.platform.framework.i18n;

import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

import static org.assertj.core.api.Assertions.assertThat;

class I18nMessageResolverTest {

    private StaticMessageSource messageSource;
    private I18nMessageResolver resolver;

    @BeforeEach
    void setUp() {
        messageSource = new StaticMessageSource();
        messageSource.addMessage("greeting", Locale.US, "Hello {0}, {1}");
        messageSource.addMessage("greeting", Locale.SIMPLIFIED_CHINESE, "你好，{0}，{1}");
        messageSource.addMessage("literal", Locale.US, "Raw {0} / fixed");
        resolver = new I18nMessageResolver(messageSource, new I18nProperties());
    }

    @AfterEach
    void tearDown() {
        SnailLocaleContext.clear();
    }

    @Test
    void shouldUseCurrentContextLocaleAndPositionalArguments() {
        SnailLocaleContext.set(Locale.US);

        assertThat(resolver.resolve("greeting", null, new Object[]{"Snail", "welcome"}))
                .isEqualTo("Hello Snail, welcome");

        SnailLocaleContext.set(Locale.SIMPLIFIED_CHINESE);

        assertThat(resolver.resolve("greeting", null, new Object[]{"蜗牛", "欢迎"}))
                .isEqualTo("你好，蜗牛，欢迎");
    }

    @Test
    void shouldPreferExplicitLocaleAndUseConfiguredDefaultWithoutContext() {
        SnailLocaleContext.set(Locale.US);

        assertThat(resolver.resolve("greeting", Locale.SIMPLIFIED_CHINESE, new Object[]{"蜗牛", "欢迎"}))
                .isEqualTo("你好，蜗牛，欢迎");

        SnailLocaleContext.clear();

        assertThat(resolver.resolve("greeting", null, new Object[]{"蜗牛", "欢迎"}))
                .isEqualTo("你好，蜗牛，欢迎");
        assertThat(resolver.resolve("greeting", Locale.US)).isEqualTo("Hello {0}, {1}");
    }

    @Test
    void shouldPassArgumentsDirectlyWithoutDoubleFormatting() {
        SnailLocaleContext.set(Locale.US);

        assertThat(resolver.resolve("literal", null, new Object[]{"{1}"}))
                .isEqualTo("Raw {1} / fixed");
    }

    @Test
    void shouldFormatDefaultMessageWhenKeyIsMissing() {
        assertThat(resolver.resolve("missing.key", Locale.US, new Object[]{"订单"}, "缺少消息：{0}"))
                .isEqualTo("缺少消息：订单");
    }

    @Test
    void shouldFallbackToMessageKeyInsteadOfThrowingWhenMessageIsMissing() {
        assertThat(resolver.resolve("missing.key", Locale.US))
                .isEqualTo("missing.key");
        assertThat(resolver.resolve("missing.key"))
                .isEqualTo("missing.key");
    }
}
