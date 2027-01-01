package com.snail.erp.app.qa;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** QA profile 下记录内部集成端点收到的请求与追踪头，用于远程客户端用例取证。 */
@Component
@Profile("qa")
@Order(Ordered.HIGHEST_PRECEDENCE)
public class QaIntegrationHitFilter extends OncePerRequestFilter {

    private static final List<String> HEADERS = List.of(
            "Accept-Language", "X-Request-Id", "X-Trace-Id", "traceparent");

    private final QaStubState state;

    public QaIntegrationHitFilter(QaStubState state) {
        this.state = state;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (path != null && path.startsWith("/api/approval/integration/")) {
            Map<String, Object> hit = new LinkedHashMap<>();
            hit.put("method", request.getMethod());
            hit.put("path", path);
            hit.put("time", Instant.now().toString());
            hit.put("hasAuthorization", request.getHeader("Authorization") != null
                    && request.getHeader("Authorization").startsWith("Bearer "));
            for (String header : HEADERS) {
                hit.put(header, request.getHeader(header));
            }
            state.recordIntegrationHit(hit);
        }
        filterChain.doFilter(request, response);
    }
}
