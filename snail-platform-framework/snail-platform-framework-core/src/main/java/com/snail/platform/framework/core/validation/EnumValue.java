package com.snail.platform.framework.core.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 枚举编码校验注解。
 *
 * <p>校验字段值（String/Integer 等）是否匹配目标枚举指定方法返回的编码值。</p>
 */
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.ANNOTATION_TYPE, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@Constraint(validatedBy = EnumValueValidator.class)
public @interface EnumValue {

    /**
     * 目标枚举类型。
     *
     * @return 枚举类
     */
    Class<? extends Enum<?>> enumClass();

    /**
     * 枚举编码方法名，默认 code()。
     *
     * @return 无参方法名
     */
    String method() default "code";

    /**
     * 校验失败消息 key。
     *
     * @return 消息模板
     */
    String message() default "{snail.validation.enum-value}";

    /**
     * 校验分组。
     *
     * @return 分组类型
     */
    Class<?>[] groups() default {};

    /**
     * 校验负载。
     *
     * @return 负载类型
     */
    Class<? extends Payload>[] payload() default {};
}
