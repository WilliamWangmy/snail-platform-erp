package com.snail.platform.framework.i18n;

import java.nio.charset.StandardCharsets;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.context.MessageSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.support.ResourceBundleMessageSource;

/**
 * 国际化自动装配：提供消息源、语言匹配器、消息解析器与 Locale 快照提供者。
 */
@AutoConfiguration(before = MessageSourceAutoConfiguration.class)
@EnableConfigurationProperties(I18nProperties.class)
public class I18nAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(MessageSource.class)
    public MessageSource messageSource(I18nProperties properties) {
        properties.validate();
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasenames(properties.normalizedBasenames());
        messageSource.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messageSource.setFallbackToSystemLocale(false);
        messageSource.setDefaultLocale(properties.getFallbackLocale());
        return messageSource;
    }

    /**
     * 注册语言标签规范化与 Locale 匹配器。
     *
     * @param properties 国际化配置
     * @return 受支持 Locale 匹配器
     */
    @Bean
    @ConditionalOnMissingBean
    public SupportedLocaleMatcher supportedLocaleMatcher(I18nProperties properties) {
        properties.validate();
        return new SupportedLocaleMatcher(
                properties.resolvedSupportedLocales(), properties.getFallbackLocale());
    }

    /**
     * 注册统一消息解析入口。
     *
     * @param messageSource 消息源
     * @param properties 国际化配置
     * @return 消息解析器
     */
    @Bean
    @ConditionalOnMissingBean
    public I18nMessageResolver i18nMessageResolver(MessageSource messageSource, I18nProperties properties) {
        properties.validate();
        return new I18nMessageResolver(messageSource, properties);
    }

    /**
     * 注册 Locale 上下文快照提供者，供 framework-bootstrap 统一收集。
     *
     * @return Locale 快照提供者
     */
    @Bean
    @ConditionalOnMissingBean
    public LocaleContextSnapshotProvider localeContextSnapshotProvider() {
        return new LocaleContextSnapshotProvider();
    }
}
