package com.snail.platform.framework.security.web;

import com.snail.platform.framework.core.context.TraceContext;
import com.snail.platform.framework.core.error.CommonErrorCode;
import com.snail.platform.framework.security.permission.PermissionChecker;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.framework.web.error.SnailErrorWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 功能权限拦截器：对声明了 {@link RequiresPermission} 的业务接口做精确匹配。
 *
 * <p>方法级声明优先于类级声明；权限缺失时通过 SnailErrorWriter 直接写出
 * 403 响应（与安全链拒权处理器同一错误出口），不进入 MVC 异常解析，
 * 也不返回内部权限规则。</p>
 */
public final class SnailPermissionInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(SnailPermissionInterceptor.class);

    /** 权限检查器。 */
    private final PermissionChecker permissionChecker;

    /** 统一错误写出器。 */
    private final SnailErrorWriter errorWriter;

    /**
     * 创建权限拦截器。
     *
     * @param permissionChecker 权限检查器
     * @param errorWriter 统一错误写出器
     */
    public SnailPermissionInterceptor(PermissionChecker permissionChecker, SnailErrorWriter errorWriter) {
        this.permissionChecker = Objects.requireNonNull(permissionChecker, "permissionChecker");
        this.errorWriter = Objects.requireNonNull(errorWriter, "errorWriter");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        RequiresPermission required = handlerMethod.getMethodAnnotation(RequiresPermission.class);
        if (required == null) {
            // 方法未声明时回退类级声明
            required = handlerMethod.getBeanType().getAnnotation(RequiresPermission.class);
        }
        if (required == null) {
            // 未声明权限校验的接口不能被当作已授权，仍须独立满足认证和业务访问控制
            return true;
        }
        if (required.value().length == 0) {
            // 显式声明了空的权限集合属于非法授权声明，按失败关闭拒绝
            log.warn("Permission denied: empty permission declaration; path={}; traceId={}",
                    request.getRequestURI(), TraceContext.get());
            errorWriter.write(response, CommonErrorCode.FORBIDDEN.defaultHttpStatus(), CommonErrorCode.FORBIDDEN);
            return false;
        }
        if (permissionChecker.hasAllPermissions(Arrays.asList(required.value()))) {
            return true;
        }
        log.warn("Permission denied: {}; path={}; traceId={}",
                String.join(",", required.value()), request.getRequestURI(), TraceContext.get());
        // 与安全链 403 响应结构保持一致：稳定错误码、本地化消息、traceId、Content-Language
        errorWriter.write(response, CommonErrorCode.FORBIDDEN.defaultHttpStatus(), CommonErrorCode.FORBIDDEN);
        return false;
    }
}
