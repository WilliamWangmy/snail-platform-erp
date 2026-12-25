package com.snail.platform.framework.web.i18n;

import com.snail.platform.framework.i18n.I18nProperties;
import com.snail.platform.framework.i18n.SnailLocaleContext;
import com.snail.platform.framework.i18n.SupportedLocaleMatcher;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.ServletException;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.util.WebUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LocaleFilterTest {

    /** default-locale 与 fallback-locale 使用不同语言，便于区分两者路径。 */
    private I18nProperties properties;

    private LocaleFilter filter;

    @BeforeEach
    void setUp() {
        properties = new I18nProperties();
        properties.setSupportedLocales(List.of("zh-CN", "en-US"));
        properties.setDefaultLocale(Locale.SIMPLIFIED_CHINESE);
        properties.setFallbackLocale(Locale.US);
        properties.validate();
        SupportedLocaleMatcher matcher =
                new SupportedLocaleMatcher(properties.resolvedSupportedLocales(), properties.getFallbackLocale());
        filter = new LocaleFilter(properties, matcher, new AcceptLanguageParser());
    }

    @AfterEach
    void cleanUp() {
        SnailLocaleContext.clear();
    }

    @Test
    void shouldSetContextAndContentLanguageFromAcceptLanguage() throws Exception {
        MockHttpServletResponse response = filterOnce("zh-CN", null);
        assertThat(response.getHeader("Content-Language")).isEqualTo("zh-CN");
    }

    @Test
    void shouldCanonicalizeLowercaseHeader() throws Exception {
        MockHttpServletResponse response = filterOnce("zh-cn", null);
        assertThat(response.getHeader("Content-Language")).isEqualTo("zh-CN");
    }

    @Test
    void shouldUseDefaultLocaleWhenHeaderMissingOrBlankOrInvalidOnly() throws Exception {
        for (String header : new String[]{null, "", "   ", "zh_CN, 123"}) {
            MockHttpServletResponse response = filterOnce(header, null);
            assertThat(response.getHeader("Content-Language"))
                    .as("header=%s", header)
                    .isEqualTo("zh-CN");
        }
    }

    @Test
    void shouldUseDefaultLocaleForWildcardOnlyHeader() throws Exception {
        MockHttpServletResponse response = filterOnce("*", null);
        assertThat(response.getHeader("Content-Language")).isEqualTo("zh-CN");
    }

    @Test
    void shouldUseFallbackLocaleWhenExplicitCandidatesUnsupported() throws Exception {
        MockHttpServletResponse response = filterOnce("fr-FR", null);
        assertThat(response.getHeader("Content-Language")).isEqualTo("en-US");
    }

    @Test
    void shouldRespectWeightOrder() throws Exception {
        MockHttpServletResponse response = filterOnce("en-US;q=0.5, zh-CN", null);
        assertThat(response.getHeader("Content-Language")).isEqualTo("zh-CN");

        response = filterOnce("zh-CN;q=0.5, en-US", null);
        assertThat(response.getHeader("Content-Language")).isEqualTo("en-US");
    }

    @Test
    void shouldExcludeZeroWeightCandidates() throws Exception {
        MockHttpServletResponse response = filterOnce("zh-CN;q=0.0, en-US", null);
        assertThat(response.getHeader("Content-Language")).isEqualTo("en-US");
    }

    @Test
    void shouldMatchLanguageLevelWhenRegionUnsupported() throws Exception {
        // zh-HK 与 zh-CN 同语言，按「同语言」规则命中 zh-CN
        MockHttpServletResponse response = filterOnce("zh-HK", null);
        assertThat(response.getHeader("Content-Language")).isEqualTo("zh-CN");
    }

    @Test
    void shouldExposeResolvedLocaleToFilterChainAndCleanUpAfterwards() throws Exception {
        Locale[] seen = new Locale[1];
        MockHttpServletResponse response = filterOnce("en-US", () -> seen[0] = SnailLocaleContext.get());
        assertThat(seen[0]).isEqualTo(Locale.US);
        assertThat(response.getHeader("Content-Language")).isEqualTo("en-US");
        // 请求结束后上下文已清理
        assertThat(SnailLocaleContext.get()).isNull();
    }

    @Test
    void shouldSkipOptionsPreflightButStillCleanUp() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("OPTIONS", "/web-probe/ping");
        MockHttpServletResponse response = new MockHttpServletResponse();
        Locale[] seen = new Locale[1];
        filter.doFilter(request, response, new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res)
                    throws IOException, ServletException {
                seen[0] = SnailLocaleContext.get();
            }
        });
        // OPTIONS 不解析语言：无上下文、无 Content-Language
        assertThat(seen[0]).isNull();
        assertThat(response.getHeader("Content-Language")).isNull();
        assertThat(SnailLocaleContext.get()).isNull();
    }

    @Test
    void shouldCleanUpWhenChainThrows() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/web-probe/ping");
        request.addHeader("Accept-Language", "zh-CN");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res)
                    throws IOException, ServletException {
                throw new IllegalStateException("chain failure");
            }
        };
        assertThatThrownBy(() -> filter.doFilter(request, response, chain))
                .isInstanceOf(IllegalStateException.class);
        // 异常路径同样完成清理
        assertThat(SnailLocaleContext.get()).isNull();
        assertThat(response.getHeader("Content-Language")).isEqualTo("zh-CN");
    }

    @Test
    void shouldResolveLocaleOnErrorDispatch() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/web-probe/error");
        request.addHeader("Accept-Language", "en-US");
        Locale[] seen = new Locale[1];
        MockFilterChain chain = new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
                seen[0] = SnailLocaleContext.get();
            }
        };
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        assertThat(seen[0]).isEqualTo(Locale.US);

        // 同一请求进入 ERROR 派发：仍按请求头协商语言并写入 Content-Language
        request.setDispatcherType(DispatcherType.ERROR);
        request.setAttribute(WebUtils.ERROR_REQUEST_URI_ATTRIBUTE, "/web-probe/error");
        MockHttpServletResponse errorResponse = new MockHttpServletResponse();
        filter.doFilter(request, errorResponse, chain);
        assertThat(seen[0]).isEqualTo(Locale.US);
        assertThat(errorResponse.getHeader("Content-Language")).isEqualTo("en-US");
        assertThat(SnailLocaleContext.get()).isNull();
    }

    @Test
    void shouldResolveLocaleOnAsyncDispatch() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/web-probe/ping");
        request.addHeader("Accept-Language", "en-US");
        request.setDispatcherType(DispatcherType.ASYNC);
        MockHttpServletResponse response = new MockHttpServletResponse();
        Locale[] seen = new Locale[1];
        MockFilterChain chain = new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res) {
                seen[0] = SnailLocaleContext.get();
            }
        };
        filter.doFilter(request, response, chain);
        assertThat(seen[0]).isEqualTo(Locale.US);
        assertThat(response.getHeader("Content-Language")).isEqualTo("en-US");
        assertThat(SnailLocaleContext.get()).isNull();
    }

    @Test
    void shouldMergeMultipleAcceptLanguageHeaderLines() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/web-probe/ping");
        request.addHeader("Accept-Language", "zh-CN;q=0.5");
        request.addHeader("Accept-Language", "en-US");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        // 多条请求头等价于逗号连接：en-US(q=1) 高于 zh-CN(q=0.5)
        assertThat(response.getHeader("Content-Language")).isEqualTo("en-US");
    }

    private MockHttpServletResponse filterOnce(String acceptLanguage, Runnable chainAction) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/web-probe/ping");
        if (acceptLanguage != null) {
            request.addHeader("Accept-Language", acceptLanguage);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res)
                    throws IOException, ServletException {
                if (chainAction != null) {
                    chainAction.run();
                }
            }
        };
        filter.doFilter(request, response, chain);
        return response;
    }
}
