package com.snail.platform.framework.security.web;

import static org.assertj.core.api.Assertions.assertThat;

import com.snail.platform.framework.i18n.I18nMessageResolver;
import com.snail.platform.framework.i18n.I18nProperties;
import com.snail.platform.framework.security.permission.PermissionChecker;
import com.snail.platform.framework.security.permission.NoPermissionRequired;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.framework.web.error.SnailErrorWriter;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

/**
 * 权限拦截器声明解析测试：方法/类级声明、继承、接口与元注解组合。
 */
class SnailPermissionInterceptorTest {

    private final Set<String> granted = new LinkedHashSet<>();
    private SnailPermissionInterceptor interceptor;
    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        PermissionChecker checker = new PermissionChecker() {
            @Override
            public boolean hasPermission(String permissionCode) {
                return granted.contains(permissionCode);
            }

            @Override
            public boolean hasAllPermissions(Collection<String> permissionCodes) {
                return !permissionCodes.isEmpty() && granted.containsAll(permissionCodes);
            }
        };
        I18nProperties properties = new I18nProperties();
        SnailErrorWriter writer = new SnailErrorWriter(
                new I18nMessageResolver(new ResourceBundleMessageSource(), properties), properties);
        interceptor = new SnailPermissionInterceptor(checker, writer);
        response = new MockHttpServletResponse();
        granted.clear();
    }

    private boolean invoke(Object bean) throws Exception {
        Method method = bean.getClass().getMethod("run");
        return interceptor.preHandle(
                new MockHttpServletRequest("GET", "/permit-probe"), response, new HandlerMethod(bean, method));
    }

    /** 无权限拒绝并写出 403；授予 sales:order:read 后放行。 */
    private void assertOrderReadEnforced(Object bean) throws Exception {
        granted.clear();
        response = new MockHttpServletResponse();
        assertThat(invoke(bean)).as("缺少 sales:order:read 时应拒绝").isFalse();
        assertThat(response.getStatus()).isEqualTo(403);
        response = new MockHttpServletResponse();
        granted.add("sales:order:read");
        assertThat(invoke(bean)).as("持有 sales:order:read 时应放行").isTrue();
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.METHOD, ElementType.TYPE})
    @RequiresPermission("sales:order:read")
    @interface ReadOrder {
    }

    interface MethodAnnotatedInterface {
        @RequiresPermission("sales:order:read")
        void run();
    }

    static class ImplementsAnnotatedMethod implements MethodAnnotatedInterface {
        @Override
        public void run() {
        }
    }

    static class SuperclassAnnotatedMethod {
        @RequiresPermission("sales:order:read")
        public void run() {
        }
    }

    static class ExtendsAnnotatedMethod extends SuperclassAnnotatedMethod {
        @Override
        public void run() {
        }
    }

    @RequiresPermission("sales:order:read")
    interface TypeAnnotatedInterface {
    }

    static class ImplementsAnnotatedType implements TypeAnnotatedInterface {
        public void run() {
        }
    }

    @RequiresPermission("sales:order:read")
    static class SuperclassAnnotatedType {
        public void run() {
        }
    }

    static class ExtendsAnnotatedType extends SuperclassAnnotatedType {
    }

    static class MetaAnnotatedMethod {
        @ReadOrder
        public void run() {
        }
    }

    interface MetaAnnotatedMethodInterface {
        @ReadOrder
        void run();
    }

    static class ImplementsMetaAnnotatedMethod implements MetaAnnotatedMethodInterface {
        public void run() {
        }
    }

    @ReadOrder
    static class MetaAnnotatedType {
        public void run() {
        }
    }

    static class ExtendsMetaAnnotatedType extends MetaAnnotatedType {
    }

    @ReadOrder
    interface MetaAnnotatedInterface {
    }

    static class ImplementsMetaAnnotatedType implements MetaAnnotatedInterface {
        public void run() {
        }
    }

    @RequiresPermission("sales:order:read")
    static class ClassLevelRead {
        public void run() {
        }

        @RequiresPermission("sales:order:write")
        public void runWrite() {
        }
    }

    static class NoPermissionDeclaration {
        public void run() {
        }
    }

    static class ExplicitNoPermission {
        @NoPermissionRequired
        public void run() {
        }
    }

    @Test
    void shouldRecognizeMethodAnnotationOnInterface() throws Exception {
        assertOrderReadEnforced(new ImplementsAnnotatedMethod());
    }

    @Test
    void shouldRecognizeMethodAnnotationOnSuperclass() throws Exception {
        assertOrderReadEnforced(new ExtendsAnnotatedMethod());
    }

    @Test
    void shouldRecognizeTypeAnnotationOnInterface() throws Exception {
        assertOrderReadEnforced(new ImplementsAnnotatedType());
    }

    @Test
    void shouldRecognizeTypeAnnotationOnSuperclass() throws Exception {
        assertOrderReadEnforced(new ExtendsAnnotatedType());
    }

    @Test
    void shouldRecognizeMetaAnnotationOnMethod() throws Exception {
        assertOrderReadEnforced(new MetaAnnotatedMethod());
        assertOrderReadEnforced(new ImplementsMetaAnnotatedMethod());
    }

    @Test
    void shouldRecognizeMetaAnnotationOnTypeAndInterface() throws Exception {
        assertOrderReadEnforced(new MetaAnnotatedType());
        assertOrderReadEnforced(new ExtendsMetaAnnotatedType());
        assertOrderReadEnforced(new ImplementsMetaAnnotatedType());
    }

    @Test
    void shouldPreferMethodDeclarationOverClassDeclaration() throws Exception {
        ClassLevelRead bean = new ClassLevelRead();
        Method write = ClassLevelRead.class.getMethod("runWrite");
        granted.add("sales:order:read");
        assertThat(interceptor.preHandle(
                        new MockHttpServletRequest("GET", "/permit-probe"),
                        response,
                        new HandlerMethod(bean, write)))
                .as("类级 sales:order:read 不得覆盖方法级 sales:order:write")
                .isFalse();
        assertThat(response.getStatus()).isEqualTo(403);

        response = new MockHttpServletResponse();
        granted.clear();
        granted.add("sales:order:write");
        assertThat(interceptor.preHandle(
                        new MockHttpServletRequest("GET", "/permit-probe"),
                        response,
                        new HandlerMethod(bean, write)))
                .as("方法级 sales:order:write 应放行")
                .isTrue();
    }

    @Test
    void shouldDenyEndpointWithoutDeclarationByDefault() throws Exception {
        assertThat(invoke(new NoPermissionDeclaration())).isFalse();
        assertThat(response.getStatus()).isEqualTo(403);
    }

    @Test
    void shouldAllowExplicitNoPermissionEndpoint() throws Exception {
        assertThat(invoke(new ExplicitNoPermission())).isTrue();
        assertThat(response.getStatus()).isEqualTo(200);
    }
}
