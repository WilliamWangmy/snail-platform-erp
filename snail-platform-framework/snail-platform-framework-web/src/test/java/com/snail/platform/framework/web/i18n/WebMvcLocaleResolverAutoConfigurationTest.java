package com.snail.platform.framework.web.i18n;

import com.snail.platform.framework.i18n.I18nAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.web.servlet.LocaleResolver;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 与 Spring Boot MVC 自动配置共同装配 LocaleResolver 的测试：验证退让条件与 Bean 名约定和 Boot 4 一致。
 */
class WebMvcLocaleResolverAutoConfigurationTest {

    private final WebApplicationContextRunner runner = new WebApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(I18nAutoConfiguration.class,
                    WebAutoConfiguration.class, WebMvcAutoConfiguration.class));

    @Test
    void shouldKeepBridgeAsOnlyLocaleResolverWhenApplicationProvidesNone() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            // Boot 自带的 AcceptHeaderLocaleResolver 与本框架桥接不会同时存在
            assertThat(context).hasSingleBean(LocaleResolver.class);
            assertThat(context.getBean("localeResolver")).isInstanceOf(SnailLocaleContextResolver.class);
        });
    }

    @Test
    void shouldBackOffBridgeAndBootDefaultForLocaleResolverNamedBean() {
        runner.withBean("localeResolver", LocaleResolver.class, AcceptHeaderLocaleResolver::new)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(SnailLocaleContextResolver.class);
                    // 应用 Bean 是唯一解析器，Boot 默认解析器与本框架桥接均已退让
                    assertThat(context.getBeansOfType(LocaleResolver.class)).hasSize(1);
                    assertThat(context.getBean("localeResolver")).isInstanceOf(AcceptHeaderLocaleResolver.class);
                });
    }
}
