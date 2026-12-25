package com.snail.platform.framework.web.trace;

import com.snail.platform.framework.core.constant.SnailMdcKeys;
import com.snail.platform.framework.core.context.TraceContext;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.util.WebUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * TraceFilter 单元测试：入口校验、首次 traceId 在 ERROR/ASYNC 派发中的复用与上下文清理。
 */
class TraceFilterTest {

    private TraceFilter filter;

    @BeforeEach
    void setUp() {
        filter = new TraceFilter();
    }

    @AfterEach
    void cleanUp() {
        TraceContext.clear();
        MDC.clear();
    }

    @Test
    void shouldReuseGeneratedTraceIdAcrossErrorAndAsyncDispatch() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/web-probe/error");
        CapturingChain chain = new CapturingChain();

        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        String firstTraceId = response.getHeader("X-Trace-Id");
        assertThat(firstTraceId).isNotBlank();
        assertThat(chain.traceId).isEqualTo(firstTraceId);
        assertThat(chain.mdcTraceId).isEqualTo(firstTraceId);
        // 请求结束后线程上下文已清理
        assertThat(TraceContext.get()).isNull();
        assertThat(MDC.get(SnailMdcKeys.TRACE_ID)).isNull();

        // ERROR 派发：复用首次解析的 traceId，不重新生成、不覆盖响应头
        request.setDispatcherType(DispatcherType.ERROR);
        request.setAttribute(WebUtils.ERROR_REQUEST_URI_ATTRIBUTE, "/web-probe/error");
        MockHttpServletResponse errorResponse = new MockHttpServletResponse();
        filter.doFilter(request, errorResponse, chain);
        assertThat(chain.traceId).isEqualTo(firstTraceId);
        assertThat(errorResponse.getHeader("X-Trace-Id")).isEqualTo(firstTraceId);
        assertThat(TraceContext.get()).isNull();

        // ASYNC 派发：仍复用同一 traceId
        request.setDispatcherType(DispatcherType.ASYNC);
        MockHttpServletResponse asyncResponse = new MockHttpServletResponse();
        filter.doFilter(request, asyncResponse, chain);
        assertThat(chain.traceId).isEqualTo(firstTraceId);
        assertThat(asyncResponse.getHeader("X-Trace-Id")).isEqualTo(firstTraceId);
        assertThat(TraceContext.get()).isNull();
    }

    @Test
    void shouldKeepValidatedTraceIdWhenIncomingHeaderIsInvalidOnLaterDispatch() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/web-probe/error");
        request.addHeader("X-Trace-Id", "bad id!");
        CapturingChain chain = new CapturingChain();

        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        String generated = response.getHeader("X-Trace-Id");
        assertThat(generated).matches("[A-Za-z0-9-]{8,64}");

        request.setDispatcherType(DispatcherType.ERROR);
        request.setAttribute(WebUtils.ERROR_REQUEST_URI_ATTRIBUTE, "/web-probe/error");
        MockHttpServletResponse errorResponse = new MockHttpServletResponse();
        filter.doFilter(request, errorResponse, chain);
        assertThat(errorResponse.getHeader("X-Trace-Id")).isEqualTo(generated);
        assertThat(chain.traceId).isEqualTo(generated);
    }

    @Test
    void shouldUseFirstTraceIdHeaderValueOnly() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/web-probe/ping");
        request.addHeader("X-Trace-Id", "first-12345678");
        request.addHeader("X-Trace-Id", "second-12345678");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        assertThat(response.getHeader("X-Trace-Id")).isEqualTo("first-12345678");
    }

    @Test
    void shouldIgnoreLaterHeaderValuesWhenFirstTraceIdIsInvalid() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/web-probe/ping");
        request.addHeader("X-Trace-Id", "bad id!");
        request.addHeader("X-Trace-Id", "second-12345678");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        assertThat(response.getHeader("X-Trace-Id"))
                .isNotEqualTo("second-12345678")
                .matches("[A-Za-z0-9-]{8,64}");
    }

    /**
     * 捕获过滤器链执行线程中的 traceId 与 MDC。
     */
    private static final class CapturingChain extends MockFilterChain {

        private String traceId;

        private String mdcTraceId;

        @Override
        public void doFilter(ServletRequest request, ServletResponse response) {
            traceId = TraceContext.get();
            mdcTraceId = MDC.get(SnailMdcKeys.TRACE_ID);
        }
    }
}
