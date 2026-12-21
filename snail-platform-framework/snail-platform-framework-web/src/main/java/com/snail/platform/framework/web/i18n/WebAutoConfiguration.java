package com.snail.platform.framework.web.i18n;

import com.snail.platform.framework.i18n.I18nProperties;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Web 层国际化装配：注册 LocaleFilter。
 */
@AutoConfiguration
@EnableConfigurationProperties(I18nProperties.class)
public class WebAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public LocaleFilter snailLocaleFilter(I18nProperties properties) {
        return new LocaleFilter(properties);
    }
}
