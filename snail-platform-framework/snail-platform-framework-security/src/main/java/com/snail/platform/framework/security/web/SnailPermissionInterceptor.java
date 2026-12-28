package com.snail.platform.framework.security.web;

import com.snail.platform.framework.core.context.TraceContext;
import com.snail.platform.framework.core.error.CommonErrorCode;
import com.snail.platform.framework.security.permission.NoPermissionRequired;
import com.snail.platform.framework.security.permission.PermissionChecker;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.framework.web.error.SnailErrorWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 功能权限拦截器：对声明了 {@link RequiresPermission} 的业务接口做精确匹配。
 *
 * <p>方法级声明优先于类级声明；声明可来自当前类、父类或接口，也可通过元注解组合。
 * 权限缺失时通过 SnailErrorWriter 直接写出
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
        RequiresPermission required = findRequiredPermission(handlerMethod);
        if (required == null) {
            // 未声明功能权限的接口默认失败关闭，公共/自助接口必须显式标注 NoPermissionRequired
            if (hasNoPermissionRequired(handlerMethod)) {
                return true;
            }
            log.warn("Permission denied: endpoint without permission declaration; path={}; traceId={}",
                    request.getRequestURI(), TraceContext.get());
            errorWriter.write(response, CommonErrorCode.FORBIDDEN.defaultHttpStatus(), CommonErrorCode.FORBIDDEN);
            return false;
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

    /**
     * 方法级声明优先于类级声明；每一级都按“当前类、父类、接口”由近到远查找并合并元注解。
     */
    private static RequiresPermission findRequiredPermission(HandlerMethod handlerMethod) {
        List<Class<?>> hierarchy = typeHierarchy(handlerMethod.getBeanType());
        Method handler = handlerMethod.getMethod();
        for (Class<?> type : hierarchy) {
            Method candidate = findDeclaredMethod(type, handler);
            if (candidate != null) {
                RequiresPermission required =
                        AnnotatedElementUtils.getMergedAnnotation(candidate, RequiresPermission.class);
                if (required != null) {
                    return required;
                }
            }
        }
        for (Class<?> type : hierarchy) {
            RequiresPermission required = AnnotatedElementUtils.getMergedAnnotation(type, RequiresPermission.class);
            if (required != null) {
                return required;
            }
        }
        return null;
    }

    /** 判断方法或类型层级是否显式标注无需功能权限。 */
    private static boolean hasNoPermissionRequired(HandlerMethod handlerMethod) {
        List<Class<?>> hierarchy = typeHierarchy(handlerMethod.getBeanType());
        Method handler = handlerMethod.getMethod();
        for (Class<?> type : hierarchy) {
            Method candidate = findDeclaredMethod(type, handler);
            if (candidate != null && AnnotatedElementUtils.hasAnnotation(candidate, NoPermissionRequired.class)) {
                return true;
            }
        }
        for (Class<?> type : hierarchy) {
            if (AnnotatedElementUtils.hasAnnotation(type, NoPermissionRequired.class)) {
                return true;
            }
        }
        return false;
    }

    /** 查找类型上声明的同签名方法，找不到返回 null。 */
    private static Method findDeclaredMethod(Class<?> type, Method handler) {
        try {
            return type.getDeclaredMethod(handler.getName(), handler.getParameterTypes());
        } catch (NoSuchMethodException ex) {
            return null;
        }
    }

    /** 类型层级顺序：当前类、父类链，然后是各层的接口及其父接口。 */
    private static List<Class<?>> typeHierarchy(Class<?> beanType) {
        List<Class<?>> hierarchy = new ArrayList<>();
        Deque<Class<?>> interfaces = new ArrayDeque<>();
        for (Class<?> current = beanType; current != null && current != Object.class; current = current.getSuperclass()) {
            hierarchy.add(current);
            interfaces.addAll(Arrays.asList(current.getInterfaces()));
        }
        while (!interfaces.isEmpty()) {
            Class<?> declared = interfaces.poll();
            if (hierarchy.contains(declared)) {
                continue;
            }
            hierarchy.add(declared);
            interfaces.addAll(Arrays.asList(declared.getInterfaces()));
        }
        return hierarchy;
    }
}
