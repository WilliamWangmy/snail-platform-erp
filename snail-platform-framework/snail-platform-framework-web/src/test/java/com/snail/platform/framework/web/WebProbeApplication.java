package com.snail.platform.framework.web;

import com.snail.platform.framework.core.constant.SnailMdcKeys;
import com.snail.platform.framework.core.context.TraceContext;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.error.CommonErrorCode;
import com.snail.platform.framework.core.error.ErrorCode;
import com.snail.platform.framework.core.error.SystemException;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.core.validation.EnumValue;
import com.snail.platform.framework.i18n.SnailLocaleContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Locale;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Web 模块集成测试应用：提供语言协商、链路追踪与统一异常处理的探针端点。
 *
 * <p>仅启用自动装配（imports 登记），不做组件扫描，避免与自动装配重复注册。</p>
 */
@Configuration(proxyBeanMethods = false)
@EnableAutoConfiguration
public class WebProbeApplication {

    /**
     * 测试专用业务错误码：消息 key 由测试资源包提供，验证业务错误码解析链路。
     */
    public enum TestErrorCode implements ErrorCode {

        /** 订单已存在冲突。 */
        ORDER_CONFLICT("test.web.order-conflict", "test.web.order-conflict", 409);

        private final String code;

        private final String messageKey;

        private final int defaultHttpStatus;

        TestErrorCode(String code, String messageKey, int defaultHttpStatus) {
            this.code = code;
            this.messageKey = messageKey;
            this.defaultHttpStatus = defaultHttpStatus;
        }

        @Override
        public String code() {
            return code;
        }

        @Override
        public String messageKey() {
            return messageKey;
        }

        @Override
        public int defaultHttpStatus() {
            return defaultHttpStatus;
        }
    }

    /**
     * 探针状态枚举：供 @EnumValue 校验使用。
     */
    public enum ProbeStatus {

        ACTIVE("ACTIVE"),

        FROZEN("FROZEN");

        private final String code;

        ProbeStatus(String code) {
            this.code = code;
        }

        public String code() {
            return code;
        }
    }

    /**
     * 校验探针命令：@NotBlank 与 @EnumValue 触发字段级校验明细。
     */
    public record ProbeCommand(
            @NotBlank String name,
            @EnumValue(enumClass = ProbeStatus.class) String status) {
    }

    /**
     * 上下文探针结果：捕获 MVC 处理线程中的 Locale、traceId 与 MDC 状态（Locale 取 BCP 47 标签）。
     */
    public record ContextProbe(
            String snailLocale,
            String holderLocale,
            String traceId,
            String mdcTraceId) {
    }

    /**
     * 探针控制器：嵌套静态类由配置类成员检测注册，不重复声明 @Bean。
     */
    @RestController
    public static class ProbeController {

        /**
         * 成功响应端点。
         */
        @GetMapping("/web-probe/ping")
        public ApiResponse<String> ping() {
            return ApiResponse.success("pong");
        }

        /**
         * 上下文端点：返回当前 Locale、traceId 与 MDC，用于断言桥接与传播。
         */
        @GetMapping("/web-probe/context")
        public ApiResponse<ContextProbe> context() {
            return ApiResponse.success(new ContextProbe(tag(SnailLocaleContext.get()),
                    tag(LocaleContextHolder.getLocale()), TraceContext.get(), MDC.get(SnailMdcKeys.TRACE_ID)));
        }

        /**
         * 业务冲突端点：抛出带测试错误码与占位参数的业务异常。
         */
        @GetMapping("/web-probe/biz-conflict")
        public ApiResponse<Void> bizConflict() {
            throw new BizException(TestErrorCode.ORDER_CONFLICT, "PO-123");
        }

        /**
         * 系统异常端点：5xx 语义。
         */
        @GetMapping("/web-probe/system")
        public ApiResponse<Void> system() {
            throw new SystemException(CommonErrorCode.SERVICE_UNAVAILABLE);
        }

        /**
         * 未处理异常端点：触发 500 兜底。
         */
        @GetMapping("/web-probe/unhandled")
        public ApiResponse<Void> unhandled() {
            throw new IllegalStateException("boom");
        }

        /**
         * 必填参数端点：缺省参数触发 400。
         */
        @GetMapping("/web-probe/param")
        public ApiResponse<Void> param(@RequestParam String required) {
            return ApiResponse.success();
        }

        /**
         * 必填请求头端点：缺失请求头触发 400。
         */
        @GetMapping("/web-probe/header")
        public ApiResponse<Void> header(@RequestHeader("X-Probe-Header") String header) {
            return ApiResponse.success();
        }

        /**
         * 必填 Cookie 端点：缺失 Cookie 触发 400。
         */
        @GetMapping("/web-probe/cookie")
        public ApiResponse<Void> cookie(@CookieValue("probe-cookie") String cookie) {
            return ApiResponse.success();
        }

        /**
         * 类型化参数端点：传入非法数字触发类型不匹配。
         */
        @GetMapping("/web-probe/type")
        public ApiResponse<Void> type(@RequestParam Long value) {
            return ApiResponse.success();
        }

        /**
         * 方法参数约束端点：@Validated + @EnumValue 触发 ConstraintViolationException。
         */
        @GetMapping("/web-probe/constraint")
        public ApiResponse<Void> constraint(
                @EnumValue(enumClass = ProbeStatus.class) @RequestParam String status) {
            return ApiResponse.success();
        }

        /**
         * 请求体校验端点：校验失败触发 400 与 data.errors[] 明细。
         */
        @PostMapping("/web-probe/valid")
        public ApiResponse<Void> valid(@Valid @RequestBody ProbeCommand command) {
            return ApiResponse.success();
        }
    }

    /**
     * 类级 {@code @Validated} 探针控制器：由 AOP 方法校验触发 ConstraintViolationException。
     */
    @Validated
    @RestController
    public static class ProbeAopValidationController {

        /**
         * AOP 方法校验端点：枚举参数非法时触发 ConstraintViolationException。
         */
        @GetMapping("/web-probe/constraint-aop")
        public ApiResponse<Void> constraintAop(
                @EnumValue(enumClass = ProbeStatus.class) @RequestParam String status) {
            return ApiResponse.success();
        }
    }

    private static String tag(Locale locale) {
        return locale == null ? null : locale.toLanguageTag();
    }
}
