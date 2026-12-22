package com.snail.platform.framework.i18n;

import java.util.Locale;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSource;
import org.springframework.context.NoSuchMessageException;

/**
 * 国际化消息统一解析入口，缺失消息时使用默认消息或 messageKey 兜底。
 */
public class I18nMessageResolver {

    private static final Logger log = LoggerFactory.getLogger(I18nMessageResolver.class);

    private final MessageSource messageSource;
    private final I18nProperties properties;

    /**
     * 创建消息解析器。
     *
     * @param messageSource 消息源
     * @param properties 国际化配置
     */
    public I18nMessageResolver(MessageSource messageSource, I18nProperties properties) {
        this.messageSource = Objects.requireNonNull(messageSource, "messageSource 不能为空");
        this.properties = Objects.requireNonNull(properties, "properties 不能为空");
    }

    /**
     * 使用当前 Locale 解析消息，缺失时返回 messageKey。
     *
     * @param messageKey 消息 key
     * @return 本地化消息或 messageKey
     */
    public String resolve(String messageKey) {
        return resolve(messageKey, null, null, null);
    }

    /**
     * 使用指定 Locale 解析无参数消息，缺失时返回 messageKey。
     *
     * @param messageKey 消息 key
     * @param locale 目标 Locale，为 null 时使用当前上下文或默认 Locale
     * @return 本地化消息或 messageKey
     */
    public String resolve(String messageKey, Locale locale) {
        return resolve(messageKey, locale, null, null);
    }

    /**
     * 解析带位置参数的消息，缺失且无默认消息时记录 WARN 并返回 messageKey。
     *
     * @param messageKey 消息 key
     * @param locale 目标 Locale，为 null 时使用当前上下文或默认 Locale
     * @param arguments MessageFormat 位置参数
     * @param defaultMessage 缺失时使用的默认消息，可为 null
     * @return 本地化消息、默认消息或 messageKey
     */
    public String resolve(String messageKey, Locale locale, Object[] arguments, String defaultMessage) {
        Locale effectiveLocale = locale != null
                ? locale
                : SnailLocaleContext.getOrDefault(properties.getDefaultLocale());
        if (defaultMessage != null) {
            return messageSource.getMessage(messageKey, arguments, defaultMessage, effectiveLocale);
        }
        try {
            return messageSource.getMessage(messageKey, arguments, effectiveLocale);
        } catch (NoSuchMessageException ex) {
            log.warn("未找到国际化消息，使用 messageKey 兜底: key={}, locale={}",
                    messageKey, effectiveLocale.toLanguageTag());
            return messageKey;
        }
    }

    /**
     * 解析带位置参数的消息，缺失时返回 messageKey。
     *
     * @param messageKey 消息 key
     * @param locale 目标 Locale，为 null 时使用当前上下文或默认 Locale
     * @param arguments MessageFormat 位置参数
     * @return 本地化消息或 messageKey
     */
    public String resolve(String messageKey, Locale locale, Object[] arguments) {
        return resolve(messageKey, locale, arguments, null);
    }
}
