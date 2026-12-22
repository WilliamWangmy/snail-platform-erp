package com.snail.platform.framework.web.error;

import com.snail.platform.framework.core.context.TraceContext;
import com.snail.platform.framework.core.error.CommonErrorCode;
import com.snail.platform.framework.i18n.I18nMessageResolver;
import com.snail.platform.framework.i18n.I18nProperties;
import com.snail.platform.framework.i18n.SnailLocaleContext;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.i18n.AcceptHeaderLocaleResolver;
import org.springframework.context.support.ResourceBundleMessageSource;

import static org.assertj.core.api.Assertions.assertThat;

class SnailErrorWriterTest {

    private SnailErrorWriter writer;

    @BeforeEach
    void setUp() {
        I18nProperties properties = new I18nProperties();
        properties.validate();
        ResourceBundleMessageSource messageSource = new ResourceBundleMessageSource();
        messageSource.setBasename("i18n/messages");
        messageSource.setDefaultEncoding("UTF-8");
        messageSource.setFallbackToSystemLocale(false);
        messageSource.setDefaultLocale(properties.getFallbackLocale());
        writer = new SnailErrorWriter(new I18nMessageResolver(messageSource, properties), properties);
    }

    @AfterEach
    void cleanUp() {
        TraceContext.clear();
        SnailLocaleContext.clear();
    }

    @Test
    void shouldWriteConsistentErrorJsonWithHeaders() throws Exception {
        TraceContext.set("trace-abc-12345");
        MockHttpServletResponse response = new MockHttpServletResponse();
        writer.write(response, CommonErrorCode.UNAUTHORIZED);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentType()).startsWith("application/json");
        assertThat(response.getCharacterEncoding()).isEqualTo(StandardCharsets.UTF_8.name());
        assertThat(response.getHeader("Content-Language")).isEqualTo("zh-CN");
        String body = response.getContentAsString(StandardCharsets.UTF_8);
        assertThat(body).contains("\"code\":\"snail.common.error.unauthorized\"");
        assertThat(body).contains("\"message\":\"未认证或登录凭证已失效\"");
        assertThat(body).contains("\"traceId\":\"trace-abc-12345\"");
    }

    @Test
    void shouldFollowRequestLocaleAndSupportCustomHttpStatus() throws Exception {
        TraceContext.set("trace-abc-12345");
        SnailLocaleContext.set(Locale.US);
        MockHttpServletResponse response = new MockHttpServletResponse();
        writer.write(response, 418, CommonErrorCode.CONFLICT);

        assertThat(response.getStatus()).isEqualTo(418);
        assertThat(response.getHeader("Content-Language")).isEqualTo("en-US");
        assertThat(response.getContentAsString(StandardCharsets.UTF_8))
                .contains("\"message\":\"Resource state conflict or duplicate operation\"");
    }
}
