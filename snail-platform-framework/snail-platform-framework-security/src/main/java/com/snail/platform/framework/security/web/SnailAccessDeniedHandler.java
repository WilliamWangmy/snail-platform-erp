package com.snail.platform.framework.security.web;

import com.snail.platform.framework.core.context.TraceContext;
import com.snail.platform.framework.core.error.CommonErrorCode;
import com.snail.platform.framework.web.error.SnailErrorWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;

/**
 * 拒权处理器：已认证但权限不足时统一返回 403。
 *
 * <p>复用 framework-web 的 SnailErrorWriter、ApiResponse、稳定错误码
 * FORBIDDEN、本地化 message、traceId 与 Content-Language；不返回验签
 * 过程、异常堆栈或内部权限规则。</p>
 */
public final class SnailAccessDeniedHandler implements AccessDeniedHandler {

    private static final Logger log = LoggerFactory.getLogger(SnailAccessDeniedHandler.class);

    /** 统一错误写出器。 */
    private final SnailErrorWriter errorWriter;

    /**
     * 创建拒权处理器。
     *
     * @param errorWriter 统一错误写出器
     */
    public SnailAccessDeniedHandler(SnailErrorWriter errorWriter) {
        this.errorWriter = Objects.requireNonNull(errorWriter, "errorWriter");
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        // 安全日志只记录错误类型与 traceId，不记录权限规则与异常消息
        log.warn("Access denied: {}; traceId={}",
                accessDeniedException == null ? "unknown" : accessDeniedException.getClass().getSimpleName(),
                TraceContext.get());
        errorWriter.write(response, CommonErrorCode.FORBIDDEN.defaultHttpStatus(), CommonErrorCode.FORBIDDEN);
    }
}
