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
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;

/**
 * 认证入口：未认证、令牌无效或过期时统一返回 401。
 *
 * <p>复用 framework-web 的 SnailErrorWriter、ApiResponse、稳定错误码
 * UNAUTHORIZED、本地化 message、traceId 与 Content-Language，不另写一套
 * 错误结构；对客户端只返回稳定错误码与本地化消息，不返回令牌内容、
 * 验签过程、异常堆栈或 IdP 原始错误。</p>
 */
public final class SnailAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private static final Logger log = LoggerFactory.getLogger(SnailAuthenticationEntryPoint.class);

    /** 统一错误写出器。 */
    private final SnailErrorWriter errorWriter;

    /**
     * 创建认证入口。
     *
     * @param errorWriter 统一错误写出器
     */
    public SnailAuthenticationEntryPoint(SnailErrorWriter errorWriter) {
        this.errorWriter = Objects.requireNonNull(errorWriter, "errorWriter");
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        // 安全日志只记录错误类型与 traceId，不记录令牌、验签细节或异常消息
        log.warn("Authentication failed: {}; traceId={}",
                authException == null ? "unknown" : authException.getClass().getSimpleName(),
                TraceContext.get());
        errorWriter.write(response, CommonErrorCode.UNAUTHORIZED.defaultHttpStatus(),
                CommonErrorCode.UNAUTHORIZED);
    }
}
