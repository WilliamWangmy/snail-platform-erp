package com.snail.platform.framework.web;

import com.snail.platform.framework.i18n.I18nAutoConfiguration;
import com.snail.platform.framework.i18n.I18nProperties;
import com.snail.platform.framework.web.error.GlobalWebExceptionHandler;
import com.snail.platform.framework.web.error.SnailErrorWriter;
import com.snail.platform.framework.web.error.WebErrorCode;
import com.snail.platform.framework.web.i18n.AcceptLanguageParser;
import com.snail.platform.framework.web.i18n.LocaleFilter;
import com.snail.platform.framework.web.i18n.SnailLocaleContextResolver;
import com.snail.platform.framework.web.i18n.WebAutoConfiguration;
import com.snail.platform.framework.web.trace.TraceFilter;
import jakarta.servlet.DispatcherType;
import java.io.IOException;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

import static org.assertj.core.api.Assertions.assertThat;

class WebAutoConfigurationTest {

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(I18nAutoConfiguration.class, WebAutoConfiguration.class));

    @Test
    void shouldDeclareWebAutoConfigurationInImportsFile() throws IOException {
        // 自动装配入口必须由 imports 文件登记
        String imports = org.springframework.util.StreamUtils.copyToString(
                new org.springframework.core.io.ClassPathResource(
                        "META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports")
                        .getInputStream(),
                java.nio.charset.StandardCharsets.UTF_8);
        assertThat(imports).contains(WebAutoConfiguration.class.getName());
    }

    @Test
    void shouldCreateAllWebBeansInServletEnvironment() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(TraceFilter.class);
            assertThat(context).hasSingleBean(LocaleFilter.class);
            assertThat(context).hasSingleBean(AcceptLanguageParser.class);
            assertThat(context).hasSingleBean(SnailLocaleContextResolver.class);
            assertThat(context).hasSingleBean(SnailErrorWriter.class);
            assertThat(context).hasSingleBean(GlobalWebExceptionHandler.class);

            // LocaleResolver 桥接唯一且来自本框架
            assertThat(context.getBeansOfType(LocaleResolver.class)).hasSize(1);

            // 过滤器顺序固定：Trace → Locale → Security(-100) → MVC
            FilterRegistrationBean<?> trace =
                    context.getBean("snailTraceFilterRegistration", FilterRegistrationBean.class);
            FilterRegistrationBean<?> locale =
                    context.getBean("snailLocaleFilterRegistration", FilterRegistrationBean.class);
            assertThat(trace.getOrder()).isEqualTo(WebFilterOrder.TRACE_FILTER);
            assertThat(locale.getOrder()).isEqualTo(WebFilterOrder.LOCALE_FILTER);
            assertThat(trace.getOrder()).isLessThan(locale.getOrder());
            assertThat(locale.getOrder()).isLessThan(-100);
            assertThat(trace.determineDispatcherTypes()).isEqualTo(
                    Set.of(DispatcherType.REQUEST, DispatcherType.ERROR, DispatcherType.ASYNC));
            assertThat(locale.determineDispatcherTypes()).isEqualTo(
                    Set.of(DispatcherType.REQUEST, DispatcherType.ERROR, DispatcherType.ASYNC));
        });
    }

    @Test
    void shouldResolveAllWebErrorCodeMessagesInSupportedLocales() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            com.snail.platform.framework.i18n.I18nMessageResolver resolver =
                    context.getBean(com.snail.platform.framework.i18n.I18nMessageResolver.class);
            for (WebErrorCode errorCode : WebErrorCode.values()) {
                assertThat(resolver.resolve(errorCode.messageKey(), java.util.Locale.SIMPLIFIED_CHINESE))
                        .as("zh message of %s", errorCode)
                        .isNotBlank()
                        .isNotEqualTo(errorCode.messageKey());
                assertThat(resolver.resolve(errorCode.messageKey(), java.util.Locale.US))
                        .as("en message of %s", errorCode)
                        .isNotBlank()
                        .isNotEqualTo(errorCode.messageKey());
            }
        });
    }

    @Test
    void shouldAppendWebBasenameToUserMessageBasename() {
        runner.withPropertyValues(
                        "snail.i18n.message-basename=classpath:i18n/messages,classpath:i18n/test/messages")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    com.snail.platform.framework.i18n.I18nProperties properties =
                            context.getBean(com.snail.platform.framework.i18n.I18nProperties.class);
                    assertThat(properties.normalizedBasenames()).containsExactly(
                            "i18n/messages", "i18n/test/messages", "i18n/web/messages");
                    com.snail.platform.framework.i18n.I18nMessageResolver resolver =
                            context.getBean(com.snail.platform.framework.i18n.I18nMessageResolver.class);
                    assertThat(resolver.resolve(WebErrorCode.METHOD_NOT_ALLOWED.messageKey(),
                            java.util.Locale.SIMPLIFIED_CHINESE)).isEqualTo("不支持的请求方法");
                });
    }

    @Test
    void shouldNotDuplicateWebBasenameWhenAlreadyConfigured() {
        runner.withPropertyValues(
                        "snail.i18n.message-basename=classpath:i18n/web/messages,classpath:i18n/messages")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    com.snail.platform.framework.i18n.I18nProperties properties =
                            context.getBean(com.snail.platform.framework.i18n.I18nProperties.class);
                    // 已包含 web basename 时不重复追加
                    assertThat(properties.normalizedBasenames()).containsExactly(
                            "i18n/web/messages", "i18n/messages");
                });
    }

    @Test
    void shouldProvideDefaultBasenamesWhenPropertyAbsent() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            com.snail.platform.framework.i18n.I18nProperties properties =
                    context.getBean(com.snail.platform.framework.i18n.I18nProperties.class);
            // 未配置 basename 时提供与 i18n 默认一致的完整值
            assertThat(properties.normalizedBasenames()).containsExactly(
                    "i18n/messages", "i18n/web/messages");
        });
    }

    @Test
    void shouldAppendWebBasenameWhenExistingOnlyContainsSimilarName() {
        runner.withPropertyValues(
                        "snail.i18n.message-basename=classpath:i18n/messages,classpath:i18n/web/messages-v2")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    com.snail.platform.framework.i18n.I18nProperties properties =
                            context.getBean(com.snail.platform.framework.i18n.I18nProperties.class);
                    // 名称相近的 basename 不是已包含：须精确匹配后仍追加 web basename
                    assertThat(properties.normalizedBasenames()).containsExactly(
                            "i18n/messages", "i18n/web/messages-v2", "i18n/web/messages");
                    com.snail.platform.framework.i18n.I18nMessageResolver resolver =
                            context.getBean(com.snail.platform.framework.i18n.I18nMessageResolver.class);
                    assertThat(resolver.resolve(WebErrorCode.METHOD_NOT_ALLOWED.messageKey(),
                            java.util.Locale.SIMPLIFIED_CHINESE)).isEqualTo("不支持的请求方法");
                });
    }

    @Test
    void shouldTreatSpacedWebBasenameAsAlreadyConfigured() {
        runner.withPropertyValues(
                        "snail.i18n.message-basename= classpath:i18n/messages , classpath:i18n/web/messages ")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    com.snail.platform.framework.i18n.I18nProperties properties =
                            context.getBean(com.snail.platform.framework.i18n.I18nProperties.class);
                    assertThat(properties.normalizedBasenames()).containsExactly(
                            "i18n/messages", "i18n/web/messages");
                });
    }

    @Test
    void shouldNotContributeBasenameOutsideServletWebApplication() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(I18nAutoConfiguration.class, WebAutoConfiguration.class))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    // 非 Servlet Web 环境不注入 basename 并入属性源
                    assertThat(context.getEnvironment()
                            .getProperty("snail.i18n.message-basename")).isNull();
                });
    }

    @Test
    void shouldBackOffForUserLocaleResolverNamedLocaleResolver() {
        AcceptHeaderLocaleResolver custom = new AcceptHeaderLocaleResolver();
        runner.withBean("localeResolver", LocaleResolver.class, () -> custom)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBeansOfType(SnailLocaleContextResolver.class)).isEmpty();
                    assertThat(context.getBeansOfType(LocaleResolver.class)).hasSize(1);
                    assertThat(context.getBean("localeResolver")).isSameAs(custom);
                });
    }

    @Test
    void shouldKeepBridgeWhenUserLocaleResolverUsesOtherBeanName() {
        AcceptHeaderLocaleResolver custom = new AcceptHeaderLocaleResolver();
        runner.withBean("customLocaleResolver", LocaleResolver.class, () -> custom)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    // 与 Spring Boot MVC 自动配置一致：仅名为 localeResolver 的 Bean 参与退让
                    assertThat(context).hasSingleBean(SnailLocaleContextResolver.class);
                    assertThat(context.getBean("localeResolver")).isInstanceOf(SnailLocaleContextResolver.class);
                    assertThat(context.getBeansOfType(LocaleResolver.class)).hasSize(2).containsValue(custom);
                });
    }

    @Test
    void shouldBackOffForUserErrorWriterAndExceptionHandler() {
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("i18n/messages");
        messageSource.setDefaultEncoding("UTF-8");
        I18nProperties properties = new I18nProperties();
        properties.validate();
        com.snail.platform.framework.i18n.I18nMessageResolver resolver =
                new com.snail.platform.framework.i18n.I18nMessageResolver(messageSource, properties);
        SnailErrorWriter customWriter = new SnailErrorWriter(resolver, properties);
        GlobalWebExceptionHandler customHandler = new GlobalWebExceptionHandler(resolver, properties, customWriter);

        runner.withBean(SnailErrorWriter.class, () -> customWriter)
                .withBean(GlobalWebExceptionHandler.class, () -> customHandler)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(SnailErrorWriter.class)).isSameAs(customWriter);
                    assertThat(context.getBean(GlobalWebExceptionHandler.class)).isSameAs(customHandler);
                });
    }

    @Test
    void shouldWrapUserTraceFilterWithFrameworkRegistration() {
        runner.withBean(TraceFilter.class, TraceFilter::new)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    FilterRegistrationBean<?> registration =
                            context.getBean("snailTraceFilterRegistration", FilterRegistrationBean.class);
                    assertThat(registration.getFilter()).isSameAs(context.getBean(TraceFilter.class));
                });
    }

    @Test
    void shouldBackOffWhenUserProvidesOwnFilterRegistration() {
        FilterRegistrationBean<TraceFilter> customRegistration = new FilterRegistrationBean<>(new TraceFilter());
        customRegistration.setOrder(-1000);
        runner.withBean("snailTraceFilterRegistration", FilterRegistrationBean.class, () -> customRegistration)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean("snailTraceFilterRegistration", FilterRegistrationBean.class))
                            .isSameAs(customRegistration);
                });
    }

    @Test
    void shouldNotCreateWebBeansOutsideServletWebApplication() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(I18nAutoConfiguration.class, WebAutoConfiguration.class))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(TraceFilter.class);
                    assertThat(context).doesNotHaveBean(LocaleFilter.class);
                    assertThat(context).doesNotHaveBean(SnailLocaleContextResolver.class);
                    assertThat(context).doesNotHaveBean(GlobalWebExceptionHandler.class);
                });
    }

    @Test
    void shouldBackOffParserForUserBean() {
        AcceptLanguageParser custom = new AcceptLanguageParser();
        runner.withBean(AcceptLanguageParser.class, () -> custom)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context.getBean(AcceptLanguageParser.class)).isSameAs(custom);
                });
    }
}
