package com.snail.platform.framework.core.constant;

/**
 * 通用 HTTP 协议头常量。
 */
public final class SnailHeaders {

    /** 链路追踪标识头，跨服务传递 traceId。 */
    public static final String TRACE_ID = "X-Trace-Id";

    /** 客户端语言协商头。 */
    public static final String ACCEPT_LANGUAGE = "Accept-Language";

    /** 响应语言标识头。 */
    public static final String CONTENT_LANGUAGE = "Content-Language";

    private SnailHeaders() {
    }
}
