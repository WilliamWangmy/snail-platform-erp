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
 * 过滤器在 finally 中清理入口上下文，并覆盖错误派发与异步派发（不依赖
 * InheritableThreadLocal；跨线程传播由使用方通过 ContextPropagator 完成）。</p>
 */
public class TraceFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        // 校验并解析传入 traceId：合法沿用、缺失或非法生成新值
        String traceId = TraceIdGenerator.resolveIncoming(request.getHeader(SnailHeaders.TRACE_ID));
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

    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        // 异步派发同样需要建立与清理入口上下文
        return false;
    }

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        // 错误派发时重建 traceId 上下文，保证错误日志与错误响应可追踪
        return false;
    }
}
