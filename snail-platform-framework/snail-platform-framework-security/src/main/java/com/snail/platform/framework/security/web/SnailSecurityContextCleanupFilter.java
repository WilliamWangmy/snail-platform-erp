package com.snail.platform.framework.security.web;

import com.snail.platform.framework.security.context.SnailIdentityHolder;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import java.io.IOException;

/**
 * 显式身份绑定兜底清理过滤器。
 *
 * <p>认证结束或请求退出时清理当前线程的主体、租户与权限绑定；即使作用域
 * 因异常未正确关闭，也不会把上一请求的身份串入下一请求。SecurityContextHolder
 * 由安全过滤链自身清理，本过滤器只负责框架显式绑定持有器。</p>
 */
public final class SnailSecurityContextCleanupFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        try {
            chain.doFilter(request, response);
        } finally {
            // 所有退出路径均清理显式身份绑定，防线程复用残留
            SnailIdentityHolder.clear();
        }
    }
}
