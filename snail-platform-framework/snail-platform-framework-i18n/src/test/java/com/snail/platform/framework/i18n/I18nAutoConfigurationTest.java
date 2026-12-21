package com.snail.platform.framework.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.springframework.context.MessageSource;

class I18nAutoConfigurationTest {

    @Test
    void resolvesMessagesByLocale() {
        I18nProperties properties = new I18nProperties();
        MessageSource messageSource = new I18nAutoConfiguration().messageSource(properties);
        assertEquals("系统内部错误",
                messageSource.getMessage("snail.common.error.internal", null, Locale.SIMPLIFIED_CHINESE));
        assertEquals("Internal server error",
                messageSource.getMessage("snail.common.error.internal", null, Locale.US));
    }

    @Test
    void localeContextIsThreadBoundAndClearable() {
        SnailLocaleContext.set(Locale.US);
        assertEquals(Locale.US, SnailLocaleContext.getOrDefault(Locale.SIMPLIFIED_CHINESE));
        SnailLocaleContext.clear();
        assertEquals(Locale.SIMPLIFIED_CHINESE,
                SnailLocaleContext.getOrDefault(Locale.SIMPLIFIED_CHINESE));
    }
}
