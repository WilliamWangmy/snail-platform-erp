package com.snail.platform.framework.i18n;

import com.snail.platform.framework.core.error.CommonErrorCode;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.context.MessageSourceAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.MessageSource;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.context.support.StaticMessageSource;

import static org.assertj.core.api.Assertions.assertThat;

class I18nAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(I18nAutoConfiguration.class));

    @Test
    void shouldCreateAllI18nBeansAndResolveCommonErrorsInSupportedLocales() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(MessageSource.class);
            assertThat(context).hasSingleBean(SupportedLocaleMatcher.class);
            assertThat(context).hasSingleBean(I18nMessageResolver.class);
            assertThat(context).hasSingleBean(LocaleContextSnapshotProvider.class);
            assertThat(context.getBean(MessageSource.class)).isInstanceOf(ResourceBundleMessageSource.class);

            I18nMessageResolver resolver = context.getBean(I18nMessageResolver.class);
            for (CommonErrorCode errorCode : CommonErrorCode.values()) {
                assertThat(resolver.resolve(errorCode.messageKey(), Locale.SIMPLIFIED_CHINESE))
                        .isNotBlank()
                        .isNotEqualTo(errorCode.messageKey());
                assertThat(resolver.resolve(errorCode.messageKey(), Locale.US))
                        .isNotBlank()
                        .isNotEqualTo(errorCode.messageKey());
            }
            assertThat(resolver.resolve(CommonErrorCode.NOT_FOUND.messageKey(), Locale.SIMPLIFIED_CHINESE))
                    .isEqualTo("请求的资源不存在");
            assertThat(resolver.resolve(CommonErrorCode.NOT_FOUND.messageKey(), Locale.US))
                    .isEqualTo("The requested resource was not found");

            I18nProperties properties = context.getBean(I18nProperties.class);
            assertThat(properties.getDefaultLocale()).isEqualTo(Locale.SIMPLIFIED_CHINESE);
            assertThat(properties.getFallbackLocale()).isEqualTo(Locale.SIMPLIFIED_CHINESE);
            assertThat(properties.resolvedSupportedLocales()).containsExactly(Locale.SIMPLIFIED_CHINESE, Locale.US);
            assertThat(properties.normalizedBasenames()).containsExactly("i18n/messages");
        });
    }

    @Test
    void shouldKeepUserMessageSourceAndResolveThroughIt() {
        StaticMessageSource customMessageSource = new StaticMessageSource();
        customMessageSource.addMessage("custom.greeting", Locale.US, "Custom hello");

        runner.withBean(MessageSource.class, () -> customMessageSource)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(MessageSource.class);
                    assertThat(context.getBean(MessageSource.class)).isSameAs(customMessageSource);
                    assertThat(context.getBean(I18nMessageResolver.class)
                            .resolve("custom.greeting", Locale.US)).isEqualTo("Custom hello");
                });
    }

    @Test
    void shouldWinOverBootMessageSourceAutoConfigurationInEitherDeclarationOrder() {
        for (boolean i18nFirst : new boolean[]{true, false}) {
            AutoConfigurations autoConfigurations = i18nFirst
                    ? AutoConfigurations.of(I18nAutoConfiguration.class, MessageSourceAutoConfiguration.class)
                    : AutoConfigurations.of(MessageSourceAutoConfiguration.class, I18nAutoConfiguration.class);

            new ApplicationContextRunner()
                    .withConfiguration(autoConfigurations)
                    .withPropertyValues("spring.messages.basename=missing-boot-messages")
                    .run(context -> {
                        assertThat(context).hasNotFailed();
                        assertThat(context).hasSingleBean(MessageSource.class);
                        assertThat(context.getBean(MessageSource.class)).isInstanceOf(ResourceBundleMessageSource.class);
                        assertThat(context.getBean(I18nMessageResolver.class).resolve(
                                CommonErrorCode.NOT_FOUND.messageKey(), Locale.SIMPLIFIED_CHINESE))
                                .isEqualTo("请求的资源不存在");
                    });
        }
    }

    @Test
    void shouldFailStartupForInvalidSupportedLocale() {
        runner.withPropertyValues("snail.i18n.supported-locales=zh-CN,en_US")
                .run(context -> assertStartupFailureContains(context.getStartupFailure(),
                        "snail.i18n.supported-locales", "en_US"));
    }

    @Test
    void shouldFailStartupForDuplicateSupportedLocaleAfterNormalization() {
        runner.withPropertyValues("snail.i18n.supported-locales=zh-CN,zh-cn")
                .run(context -> assertStartupFailureContains(context.getStartupFailure(),
                        "snail.i18n.supported-locales", "zh-cn"));
    }

    @Test
    void shouldFailStartupForLocaleOutsideSupportedLocales() {
        runner.withPropertyValues("snail.i18n.supported-locales=zh-CN",
                        "snail.i18n.default-locale=en-US")
                .run(context -> assertStartupFailureContains(context.getStartupFailure(),
                        "snail.i18n.default-locale", "en-US"));
    }

    @Test
    void shouldFailStartupForNonCanonicalRawDefaultLocale() {
        runner.withPropertyValues("snail.i18n.default-locale=en_US")
                .run(context -> assertStartupFailureContains(context.getStartupFailure(),
                        "snail.i18n.default-locale", "en_US"));
    }

    @Test
    void shouldFailStartupForMalformedRawLocaleValues() {
        for (String invalidValue : List.of("not a tag", "zh--CN", "en-", "en-US-", "und")) {
            runner.withPropertyValues("snail.i18n.default-locale=" + invalidValue)
                    .run(context -> assertStartupFailureContains(context.getStartupFailure(),
                            "snail.i18n.default-locale", invalidValue));
            runner.withPropertyValues("snail.i18n.fallback-locale=" + invalidValue)
                    .run(context -> assertStartupFailureContains(context.getStartupFailure(),
                            "snail.i18n.fallback-locale", invalidValue));
        }
    }

    @Test
    void shouldFailStartupForInvalidFallbackLocale() {
        runner.withPropertyValues("snail.i18n.fallback-locale=en_US")
                .run(context -> assertStartupFailureContains(context.getStartupFailure(),
                        "snail.i18n.fallback-locale", "en_US"));
    }

    @Test
    void shouldFailStartupForInvalidMessageBasename() {
        runner.withPropertyValues("snail.i18n.message-basename=i18n/messages")
                .run(context -> assertStartupFailureContains(context.getStartupFailure(),
                        "snail.i18n.message-basename", "i18n/messages"));
    }

    @Test
    void shouldCleanLocaleContextUsedByResolver() {
        runner.run(context -> {
            I18nMessageResolver resolver = context.getBean(I18nMessageResolver.class);
            SnailLocaleContext.set(Locale.US);
            try {
                assertThat(resolver.resolve(CommonErrorCode.FORBIDDEN.messageKey()))
                        .isEqualTo("You do not have permission to access this resource");
            } finally {
                SnailLocaleContext.clear();
            }
            assertThat(SnailLocaleContext.get()).isNull();
        });
    }

    private static void assertStartupFailureContains(Throwable startupFailure,
                                                      String propertyName, String invalidValue) {
        assertThat(startupFailure).isNotNull();
        Throwable rootCause = startupFailure;
        while (rootCause.getCause() != null && rootCause.getCause() != rootCause) {
            rootCause = rootCause.getCause();
        }
        assertThat(rootCause).isInstanceOf(IllegalArgumentException.class);
        assertThat(rootCause)
                .hasMessageContaining(propertyName)
                .hasMessageContaining(invalidValue);
    }
}
