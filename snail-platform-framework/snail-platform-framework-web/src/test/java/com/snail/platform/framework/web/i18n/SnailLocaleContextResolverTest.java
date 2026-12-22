package com.snail.platform.framework.web.i18n;

import com.snail.platform.framework.i18n.I18nProperties;
import com.snail.platform.framework.i18n.SnailLocaleContext;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.SimpleLocaleContext;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class SnailLocaleContextResolverTest {

    private I18nProperties properties;

    private SnailLocaleContextResolver resolver;

    @BeforeEach
    void setUp() {
        properties = new I18nProperties();
        properties.setSupportedLocales(List.of("zh-CN", "en-US"));
        properties.setDefaultLocale(Locale.SIMPLIFIED_CHINESE);
        properties.setFallbackLocale(Locale.US);
        properties.validate();
        resolver = new SnailLocaleContextResolver(properties);
    }

    @AfterEach
    void cleanUp() {
        SnailLocaleContext.clear();
    }

    @Test
    void shouldReuseLocaleWrittenByLocaleFilter() {
        SnailLocaleContext.set(Locale.US);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/web-probe/ping");
        assertThat(resolver.resolveLocaleContext(request).getLocale()).isEqualTo(Locale.US);
    }

    @Test
    void shouldFallBackToDefaultLocaleWhenContextMissing() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/web-probe/ping");
        assertThat(resolver.resolveLocaleContext(request).getLocale()).isEqualTo(Locale.SIMPLIFIED_CHINESE);
    }

    @Test
    void shouldDelegateExplicitSwitchToSnailLocaleContext() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/web-probe/ping");
        resolver.setLocaleContext(request, null, new SimpleLocaleContext(Locale.US));
        assertThat(SnailLocaleContext.get()).isEqualTo(Locale.US);

        resolver.setLocaleContext(request, null, null);
        assertThat(SnailLocaleContext.get()).isNull();
    }
}
