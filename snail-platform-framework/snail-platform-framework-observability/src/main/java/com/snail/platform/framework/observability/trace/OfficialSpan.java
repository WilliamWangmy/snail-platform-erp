package com.snail.platform.framework.observability.trace;

/**
 * 官方 Span 的最小只读视图，只携带关联标识，不向公共签名暴露任何第三方追踪类型。
 *
 * @param traceId 官方 traceId，可为空或空白
 * @param spanId 官方 spanId，可为空或空白
 */
public record OfficialSpan(String traceId, String spanId) {

    /** 是否包含可用的 traceId；空白按缺失处理。 */
    public boolean hasTraceId() {
        return traceId != null && !traceId.isBlank();
    }

    /** 是否包含可用的 spanId；空白按缺失处理。 */
    public boolean hasSpanId() {
        return spanId != null && !spanId.isBlank();
    }
}
