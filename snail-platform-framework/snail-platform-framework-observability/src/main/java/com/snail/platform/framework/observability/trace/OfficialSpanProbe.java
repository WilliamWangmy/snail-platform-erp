package com.snail.platform.framework.observability.trace;

import java.lang.reflect.Method;

/**
 * 官方追踪 SDK 的可选反射探针：只读取当前 Span 的关联标识，SDK 缺失或实现不兼容时返回 null。
 *
 * <p>不缓存 SDK 类型，任何反射异常都被隔离，保证追踪组件问题不会传播到业务链路。</p>
 */
final class OfficialSpanProbe {

    /** 官方 OpenTelemetry Span 的全限定类名。 */
    private static final String OTEL_SPAN_CLASS = "io.opentelemetry.api.trace.Span";

    /** 工具类不允许实例化。 */
    private OfficialSpanProbe() {
    }

    /**
     * 从官方 Micrometer Tracer 实例读取当前 Span。
     *
     * @param tracer 官方 Tracer 实例，可为空
     * @return 当前 Span 的只读视图；无活动 Span 或无法读取时返回 null
     */
    static OfficialSpan fromTracer(Object tracer) {
        if (tracer == null) {
            return null;
        }
        try {
            Object span = invokeNoArg(tracer, "currentSpan");
            if (span == null) {
                return null;
            }
            return new OfficialSpan(text(invokeNoArg(span, "traceId")), text(invokeNoArg(span, "spanId")));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    /**
     * 读取 OpenTelemetry 静态当前 Span，用于没有显式 Tracer Bean 但 OTel 已接入的场景。
     *
     * @return 当前有效 Span 的只读视图；SDK 缺失、无有效 Span 或无法读取时返回 null
     */
    static OfficialSpan fromOpenTelemetry() {
        try {
            Class<?> spanType = Class.forName(OTEL_SPAN_CLASS);
            Object span = spanType.getMethod("current").invoke(null);
            if (span == null) {
                return null;
            }
            Object spanContext = invokeNoArg(span, "getSpanContext");
            if (spanContext == null || !Boolean.TRUE.equals(invokeNoArg(spanContext, "isValid"))) {
                return null;
            }
            String traceId = text(invokeNoArg(spanContext, "getTraceId"));
            if (traceId == null) {
                return null;
            }
            return new OfficialSpan(traceId, text(invokeNoArg(spanContext, "getSpanId")));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    /** 反射调用公开无参方法；不要求实现类为 public，避免内部实现类导致误判。 */
    private static Object invokeNoArg(Object target, String methodName) throws ReflectiveOperationException {
        Method method = target.getClass().getMethod(methodName);
        method.trySetAccessible();
        return method.invoke(target);
    }

    /** 只接受非空白字符串，其他类型或空白统一视为缺失。 */
    private static String text(Object value) {
        return value instanceof String text && !text.isBlank() ? text : null;
    }
}
