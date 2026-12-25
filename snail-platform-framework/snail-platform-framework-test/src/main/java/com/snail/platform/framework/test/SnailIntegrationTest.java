package com.snail.platform.framework.test;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.junit.jupiter.api.Tag;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.annotation.AliasFor;
import org.springframework.test.context.ActiveProfiles;

/**
 * 标识需要完整 Spring Boot 应用上下文的集成测试，并统一激活 test Profile 与 integration 标签。
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Inherited
@SpringBootTest
@ActiveProfiles("test")
@Tag("integration")
public @interface SnailIntegrationTest {

    /**
     * 透传 Spring Boot 测试的配置类；默认不额外指定配置类。
     *
     * @return Spring Boot 应用配置类
     */
    @AliasFor(annotation = SpringBootTest.class, attribute = "classes")
    Class<?>[] classes() default {};

    /**
     * 透传测试 Web 环境；默认使用 MOCK，不启动真实端口。
     *
     * @return 测试 Web 环境
     */
    @AliasFor(annotation = SpringBootTest.class, attribute = "webEnvironment")
    SpringBootTest.WebEnvironment webEnvironment() default SpringBootTest.WebEnvironment.MOCK;

    /**
     * 透传测试内联配置属性；默认不追加属性。
     *
     * @return 内联属性键值
     */
    @AliasFor(annotation = SpringBootTest.class, attribute = "properties")
    String[] properties() default {};
}
