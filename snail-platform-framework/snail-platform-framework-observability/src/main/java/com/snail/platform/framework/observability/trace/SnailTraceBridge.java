package com.snail.platform.framework.observability.trace;

import com.snail.platform.framework.core.context.TraceContext;
import org.springframework.util.StringUtils;

import java.util.function.Supplier;

/**
 * traceId 统一入口：官方 Span 有效时取官方值，否则回落 core {@link TraceContext}。
 *
 * <p>桥接只做读取和单向同步，不创建或结束 Span，不导出、不采样，也不替代官方追踪的 HTTP 接入；
 * 使用方在业务入口调用 {@link #syncToCore()} 后，core 的 MDC、日志与异步传播即可沿用官方 traceId。</p>
 */
public final class SnailTraceBridge {

    /** 官方 Span 读取器；返回 null 表示当前没有官方上下文，由 core 兜底。 */
    private final Supplier<OfficialSpan> officialSpanSource;

    /** 创建默认桥接：尝试反射读取 OpenTelemetry 静态当前 Span，SDK 缺失时只回落 core。 */
    public SnailTraceBridge() {
        this(() -> OfficialSpanProbe.fromOpenTelemetry());
    }

    /**
     * 使用外部提供的官方 Span 读取器创建桥接，便于接入非 OTel 的官方实现或在测试中注入。
     *
     * @param officialSpanSource 官方 Span 读取器；null 等价于没有官方来源
     */
    public SnailTraceBridge(Supplier<OfficialSpan> officialSpanSource) {
        this.officialSpanSource = officialSpanSource;
    }

    /**
     * 基于官方 Micrometer Tracer 对象创建桥接；仅通过反射探测其类型，不引入 Micrometer Tracing 编译依赖。
     *
     * @param tracer 官方 Tracer 实例，可为 null
     * @return 读取官方 Span 并在不可用时回落 core 的桥接
     */
    public static SnailTraceBridge forTracer(Object tracer) {
        if (tracer == null) {
            return new SnailTraceBridge();
        }
        return new SnailTraceBridge(() -> {
            OfficialSpan tracerSpan = OfficialSpanProbe.fromTracer(tracer);
            return tracerSpan != null ? tracerSpan : OfficialSpanProbe.fromOpenTelemetry();
        });
    }

    /**
     * 返回当前有效 traceId：官方 Span 优先，没有官方 traceId 时使用 core 值；都没有时返回 null。
     *
     * @return 当前 traceId，可能为 null
     */
    public String currentTraceId() {
        OfficialSpan officialSpan = officialSpan();
        if (officialSpan != null) {
            return officialSpan.traceId();
        }
        String coreTraceId = TraceContext.get();
        return StringUtils.hasText(coreTraceId) ? coreTraceId : null;
    }

    /**
     * 返回当前官方 Span 的 spanId；没有有效官方 Span 或 spanId 时返回 null，不用 core 值填充。
     *
     * @return 当前 spanId，可能为 null
     */
    public String currentSpanId() {
        OfficialSpan officialSpan = officialSpan();
        return officialSpan != null && officialSpan.hasSpanId() ? officialSpan.spanId() : null;
    }

    /** 当前线程是否存在带有效 traceId 的官方 Span。 */
    public boolean hasOfficialSpan() {
        return officialSpan() != null;
    }

    /**
     * 把官方 traceId 单向同步到 core {@link TraceContext}（同步写入其 MDC 字段）。
     * 没有官方 traceId 时保留 core 现值（即 traceId 回退），两者都没有时清理 core，不能生成新值。
     *
     * @return 同步后的当前 traceId；没有任何来源时返回 null
     */
    public String syncToCore() {
        String traceId = currentTraceId();
        if (traceId == null) {
            TraceContext.clear();
            return null;
        }
        TraceContext.set(traceId);
        return traceId;
    }

    /**
     * 清理 core traceId 及其 MDC 字段；不结束官方 Span，也不修改官方追踪管理的 spanId。
     */
    public void clear() {
        TraceContext.clear();
    }

    /** 读取官方 Span 视图；读取器为空、抛异常或未给出有效 traceId 时统一按无官方上下文处理。 */
    private OfficialSpan officialSpan() {
        if (officialSpanSource == null) {
            return null;
        }
        try {
            OfficialSpan span = officialSpanSource.get();
            return span != null && span.hasTraceId() ? span : null;
        } catch (RuntimeException | LinkageError unavailable) {
            return null;
        }
    }
}
