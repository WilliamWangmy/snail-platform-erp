package com.snail.platform.framework.web.trace;

import com.snail.platform.framework.core.constant.SnailHeaders;
import com.snail.platform.framework.core.context.TraceContext;
import com.snail.platform.framework.core.context.TraceIdGenerator;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 请求链路追踪过滤器。
 *
 * <p>HTTP 入口 traceId 适配：从请求头 X-Trace-Id 接收 traceId，经
 * {@link TraceIdGenerator#resolveIncoming(String)} 校验长度与字符集（8-64 位字母数字连字符），
 * 合法则沿用、缺失或非法时生成新值，不无条件信任客户端输入。</p>
 *
 * <p>traceId 写入 {@link TraceContext} 与日志 MDC，并同步写入响应头 X-Trace-Id；
 * 响应头与 {@code ApiResponse.traceId} 同源，成功、失败与异常响应均携带可追踪标识。
 * 首次解析出的 traceId 保存在请求属性中，ERROR/ASYNC 派发复用同一标识，不重新生成或覆盖响应头。
 * 过滤器在 finally 中清理入口上下文（不删除请求属性）；多条 X-Trace-Id 请求头仅取首条参与校验。
 * 不依赖 InheritableThreadLocal，跨线程传播由使用方通过 ContextPropagator 完成。</p>
 */
public class TraceFilter extends OncePerRequestFilter {

    /** 保存首次解析 traceId 的请求属性名，供 ERROR/ASYNC 派发复用。 */
    public static final String TRACE_ID_ATTRIBUTE = TraceFilter.class.getName() + ".traceId";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String traceId = resolveTraceId(request);
        TraceContext.set(traceId);
        // 先写响应头，成功、失败与异常响应均可携带同一追踪标识
        response.setHeader(SnailHeaders.TRACE_ID, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            // 正常与异常退出路径均清理 ThreadLocal 与 MDC，防止线程复用串号
            TraceContext.clear();
        }
    }

    /**
     * 同一请求的后续派发复用首次解析结果；首次进入时校验请求头，合法沿用、缺失或非法生成新值。
     */
    private static String resolveTraceId(HttpServletRequest request) {
        Object stored = request.getAttribute(TRACE_ID_ATTRIBUTE);
        if (stored instanceof String storedTraceId && TraceIdGenerator.isValid(storedTraceId)) {
            return storedTraceId;
        }
        String traceId = TraceIdGenerator.resolveIncoming(request.getHeader(SnailHeaders.TRACE_ID));
        request.setAttribute(TRACE_ID_ATTRIBUTE, traceId);
        return traceId;
    }

    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        // 异步派发复用同一 traceId 建立与清理入口上下文
        return false;
    }

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        // 错误派发复用同一 traceId 重建上下文，保证错误日志与响应头、响应体同源
        return false;
    }
}
