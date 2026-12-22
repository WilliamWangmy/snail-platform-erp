package com.snail.platform.framework.web.trace;

import com.snail.platform.framework.core.constant.SnailHeaders;
import com.snail.platform.framework.core.constant.SnailMdcKeys;
import com.snail.platform.framework.core.context.TraceContext;
import com.snail.platform.framework.i18n.SnailLocaleContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * TraceFilter 与 LocaleResolver 桥接 MockMvc 集成测试。
 *
 * <p>覆盖：上游 traceId 校验与沿用、响应头与响应体同源、LocaleFilter → LocaleContextHolder
 * 桥接一致性、default-locale 与 fallback-locale 区分、请求结束后的上下文清理。</p>
 */
@SpringBootTest(classes = com.snail.platform.framework.web.WebProbeApplication.class,
        properties = "snail.i18n.fallback-locale=en-US")
@AutoConfigureMockMvc
class TraceLocaleIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @AfterEach
    void cleanUp() {
        TraceContext.clear();
        SnailLocaleContext.clear();
        MDC.clear();
    }

    @Test
    void shouldReuseValidIncomingTraceIdAndKeepHeaderAndBodyConsistent() throws Exception {
        MvcResult result = mockMvc.perform(get("/web-probe/ping").header(SnailHeaders.TRACE_ID, "trace-abc-12345"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andReturn();
        assertThat(result.getResponse().getHeader(SnailHeaders.TRACE_ID)).isEqualTo("trace-abc-12345");
        assertThat(result.getResponse().getContentAsString()).contains("\"traceId\":\"trace-abc-12345\"");
    }

    @Test
    void shouldGenerateTraceIdWhenHeaderMissing() throws Exception {
        MvcResult result = mockMvc.perform(get("/web-probe/ping"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(result.getResponse().getHeader(SnailHeaders.TRACE_ID)).matches("[A-Za-z0-9-]{8,64}");
    }

    @Test
    void shouldGenerateTraceIdWhenHeaderInvalid() throws Exception {
        for (String incoming : new String[]{"bad id!", "short", "x".repeat(65)}) {
            MvcResult result = mockMvc.perform(get("/web-probe/ping")
                            .header(SnailHeaders.TRACE_ID, incoming))
                    .andExpect(status().isOk())
                    .andReturn();
            String traceId = result.getResponse().getHeader(SnailHeaders.TRACE_ID);
            assertThat(traceId).as("incoming=%s", incoming).matches("[A-Za-z0-9-]{8,64}");
            assertThat(traceId).isNotEqualTo(incoming);
        }
    }

    @Test
    void shouldCarryTraceIdOnErrorResponseAndCleanUpAfterRequest() throws Exception {
        MvcResult result = mockMvc.perform(get("/web-probe/unhandled").header(SnailHeaders.TRACE_ID, "trace-abc-12345"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.traceId").value("trace-abc-12345"))
                .andReturn();
        assertThat(result.getResponse().getHeader(SnailHeaders.TRACE_ID)).isEqualTo("trace-abc-12345");
        assertContextCleaned();
    }

    @Test
    void shouldPropagateLocaleAndTraceIntoMvcHandlerAndCleanUpAfterwards() throws Exception {
        MvcResult result = mockMvc.perform(get("/web-probe/context")
                        .header("Accept-Language", "zh-CN")
                        .header(SnailHeaders.TRACE_ID, "trace-abc-12345"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.snailLocale").value("zh-CN"))
                .andExpect(jsonPath("$.data.holderLocale").value("zh-CN"))
                .andExpect(jsonPath("$.data.traceId").value("trace-abc-12345"))
                .andExpect(jsonPath("$.data.mdcTraceId").value("trace-abc-12345"))
                .andReturn();
        assertThat(result.getResponse().getHeader("Content-Language")).isEqualTo("zh-CN");
        assertContextCleaned();
    }

    @Test
    void shouldUseDefaultLocaleWhenHeaderMissing() throws Exception {
        MvcResult result = mockMvc.perform(get("/web-probe/context"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.snailLocale").value("zh-CN"))
                .andExpect(jsonPath("$.data.holderLocale").value("zh-CN"))
                .andReturn();
        assertThat(result.getResponse().getHeader("Content-Language")).isEqualTo("zh-CN");
        assertContextCleaned();
    }

    @Test
    void shouldUseFallbackLocaleWhenExplicitCandidatesUnsupported() throws Exception {
        MvcResult result = mockMvc.perform(get("/web-probe/context").header("Accept-Language", "fr-FR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.snailLocale").value("en-US"))
                .andExpect(jsonPath("$.data.holderLocale").value("en-US"))
                .andReturn();
        assertThat(result.getResponse().getHeader("Content-Language")).isEqualTo("en-US");
        assertContextCleaned();
    }

    @Test
    void shouldLocalizeErrorMessagesWithResolvedLocale() throws Exception {
        mockMvc.perform(get("/web-probe/biz-conflict").header("Accept-Language", "fr-FR"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Order PO-123 already exists"));
    }

    private void assertContextCleaned() {
        // 请求结束或异常后线程上下文已清理
        assertThat(SnailLocaleContext.get()).isNull();
        assertThat(TraceContext.get()).isNull();
        assertThat(MDC.get(SnailMdcKeys.TRACE_ID)).isNull();
    }
}
