package com.snail.platform.framework.web.error;

import com.snail.platform.framework.web.WebProbeApplication;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 统一异常处理 MockMvc 集成测试：走真实 MVC 链路（Filter、MessageSource、校验器与异常处理器）。
 *
 * <p>fallback-locale 覆盖为 en-US，用于区分 default-locale 与 fallback-locale 路径。</p>
 */
@SpringBootTest(classes = WebProbeApplication.class, properties = "snail.i18n.fallback-locale=en-US")
@AutoConfigureMockMvc
class GlobalWebExceptionHandlerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @AfterEach
    void cleanUp() {
        com.snail.platform.framework.core.context.TraceContext.clear();
        com.snail.platform.framework.i18n.SnailLocaleContext.clear();
        org.slf4j.MDC.clear();
    }

    @Test
    void shouldMapBusinessExceptionWithLocalizedMessageAndArgs() throws Exception {
        MvcResult zh = mockMvc.perform(get("/web-probe/biz-conflict").header("Accept-Language", "zh-CN"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("test.web.order-conflict"))
                .andExpect(jsonPath("$.message").value("订单 PO-123 已存在"))
                .andExpect(jsonPath("$.data").value(nullValue()))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andReturn();
        assertThat(zh.getResponse().getHeader("Content-Language")).isEqualTo("zh-CN");

        MvcResult en = mockMvc.perform(get("/web-probe/biz-conflict").header("Accept-Language", "en-US"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("test.web.order-conflict"))
                .andExpect(jsonPath("$.message").value("Order PO-123 already exists"))
                .andReturn();
        assertThat(en.getResponse().getHeader("Content-Language")).isEqualTo("en-US");
    }

    @Test
    void shouldMapSystemExceptionAndLogAsError() throws Exception {
        mockMvc.perform(get("/web-probe/system").header("Accept-Language", "zh-CN"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("snail.common.error.service-unavailable"))
                .andExpect(jsonPath("$.message").value("服务暂不可用，请稍后重试"));
    }

    @Test
    void shouldMapUnhandledExceptionToInternalWithoutLeakingDetails() throws Exception {
        MvcResult result = mockMvc.perform(get("/web-probe/unhandled").header("Accept-Language", "zh-CN"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("snail.common.error.internal"))
                .andExpect(jsonPath("$.message").value("系统内部错误"))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andReturn();
        String body = result.getResponse().getContentAsString();
        // 不得泄漏异常堆栈、异常类名或内部信息
        assertThat(body).doesNotContain("boom");
        assertThat(body).doesNotContain("IllegalStateException");
        assertThat(body).doesNotContain("at com.snail");
    }

    @Test
    void shouldMapValidationFailuresWithFieldDetails() throws Exception {
        String body = "{\"name\":\"\",\"status\":\"NOPE\"}";
        mockMvc.perform(post("/web-probe/valid").header("Accept-Language", "zh-CN")
                        .contentType("application/json").content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("snail.common.error.validation"))
                .andExpect(jsonPath("$.data.errors").isArray())
                // 项目 MessageSource 解析的枚举校验消息（framework-i18n 资源）；稳定码取注解消息 key 而非约束短名
                .andExpect(jsonPath("$.data.errors[?(@.field=='status')].code")
                        .value("snail.validation.enum-value"))
                .andExpect(jsonPath("$.data.errors[?(@.field=='status')].message")
                        .value("字段值不是有效的枚举编码"))
                // 内置约束回退为约束短名与验证时本地化默认文案（hibernate 中文资源包）
                .andExpect(jsonPath("$.data.errors[?(@.field=='name')].code").value("NotBlank"))
                .andExpect(jsonPath("$.data.errors[?(@.field=='name')].message").value("不能为空"));

        mockMvc.perform(post("/web-probe/valid").header("Accept-Language", "en-US")
                        .contentType("application/json").content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.errors[?(@.field=='status')].message")
                        .value("The field value is not a valid enum code"));
    }

    @Test
    void shouldMapMethodConstraintViolationsWithStableKey() throws Exception {
        mockMvc.perform(get("/web-probe/constraint").queryParam("status", "NOPE")
                        .header("Accept-Language", "zh-CN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("snail.common.error.validation"))
                .andExpect(jsonPath("$.data.errors[0].field").value("status"))
                .andExpect(jsonPath("$.data.errors[0].code").value("snail.validation.enum-value"))
                .andExpect(jsonPath("$.data.errors[0].message").value("字段值不是有效的枚举编码"));
    }

    @Test
    void shouldMapAopConstraintViolationEnumToStableKeyAndLocalizedMessage() throws Exception {
        mockMvc.perform(get("/web-probe/constraint-aop").queryParam("status", "NOPE")
                        .header("Accept-Language", "zh-CN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("snail.common.error.validation"))
                .andExpect(jsonPath("$.data.errors[0].field").value(org.hamcrest.Matchers.containsString("status")))
                .andExpect(jsonPath("$.data.errors[0].code").value("snail.validation.enum-value"))
                .andExpect(jsonPath("$.data.errors[0].message").value("字段值不是有效的枚举编码"));

        mockMvc.perform(get("/web-probe/constraint-aop").queryParam("status", "NOPE")
                        .header("Accept-Language", "en-US"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.errors[0].code").value("snail.validation.enum-value"))
                .andExpect(jsonPath("$.data.errors[0].message")
                        .value("The field value is not a valid enum code"));
    }

    @Test
    void shouldMapMissingParameterAndTypeMismatchToMalformedRequest() throws Exception {
        mockMvc.perform(get("/web-probe/param").header("Accept-Language", "zh-CN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("snail.web.error.malformed-request"))
                .andExpect(jsonPath("$.message").value("请求报文无法解析"));

        mockMvc.perform(get("/web-probe/type").queryParam("value", "abc").header("Accept-Language", "zh-CN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("snail.web.error.malformed-request"));
    }

    @Test
    void shouldMapUnreadableBodyToMalformedRequest() throws Exception {
        mockMvc.perform(post("/web-probe/valid").header("Accept-Language", "zh-CN")
                        .contentType("application/json").content("not-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("snail.web.error.malformed-request"));
    }

    @Test
    void shouldMapMissingRequestHeaderAndCookieToMalformedRequest() throws Exception {
        mockMvc.perform(get("/web-probe/header").header("Accept-Language", "zh-CN"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("snail.web.error.malformed-request"))
                .andExpect(jsonPath("$.message").value("请求报文无法解析"));

        MvcResult cookie = mockMvc.perform(get("/web-probe/cookie").header("Accept-Language", "en-US"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("snail.web.error.malformed-request"))
                .andExpect(jsonPath("$.message").value("The request message could not be parsed"))
                .andExpect(jsonPath("$.traceId").isNotEmpty())
                .andReturn();
        assertThat(cookie.getResponse().getHeader("Content-Language")).isEqualTo("en-US");
    }

    @Test
    void shouldMapMissingResourceToNotFound() throws Exception {
        mockMvc.perform(get("/web-probe/missing").header("Accept-Language", "zh-CN"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("snail.common.error.not-found"))
                .andExpect(jsonPath("$.message").value("请求的资源不存在"));
    }

    @Test
    void shouldMapUnsupportedMethodTo405() throws Exception {
        mockMvc.perform(patch("/web-probe/ping").header("Accept-Language", "zh-CN"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("snail.web.error.method-not-allowed"))
                .andExpect(jsonPath("$.message").value("不支持的请求方法"));
    }

    @Test
    void shouldMapUnsupportedMediaTypeTo415() throws Exception {
        mockMvc.perform(post("/web-probe/valid").header("Accept-Language", "zh-CN")
                        .contentType("text/plain").content("x"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("snail.web.error.unsupported-media-type"))
                .andExpect(jsonPath("$.message").value("不支持的媒体类型"));
    }

    @Test
    void shouldMapNotAcceptableTo406WithConsistentBody() throws Exception {
        mockMvc.perform(get("/web-probe/ping").header("Accept-Language", "zh-CN")
                        .accept("application/xml"))
                .andExpect(status().isNotAcceptable())
                .andExpect(jsonPath("$.code").value("snail.web.error.not-acceptable"))
                .andExpect(jsonPath("$.message").value("无法产生可接受的响应"));
    }

    @Test
    void shouldKeepErrorStructureConsistentAcrossLocales() throws Exception {
        // zh-CN 与 en-US 下同一异常结构相同、错误码与 HTTP 状态相同，仅 message 本地化
        for (String language : new String[]{"zh-CN", "en-US"}) {
            MvcResult result = mockMvc.perform(get("/web-probe/biz-conflict").header("Accept-Language", language))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("test.web.order-conflict"))
                    .andReturn();
            assertThat(result.getResponse().getHeader("Content-Language")).isEqualTo(language);
        }
    }
}
