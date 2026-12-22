package com.snail.platform.framework.core.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.lang.reflect.Method;

/**
 * 枚举编码校验器实现。
 */
public class EnumValueValidator implements ConstraintValidator<EnumValue, Object> {

    /** 目标枚举类。 */
    private Class<? extends Enum<?>> enumClass;

    /** 枚举编码取值方法。 */
    private Method codeMethod;

    /**
     * 初始化枚举类型与编码取值方法。
     *
     * @param annotation 注解配置
     */
    @Override
    public void initialize(EnumValue annotation) {
        // 记录枚举类型并在初始化阶段解析编码方法，避免每次校验反射查找
        this.enumClass = annotation.enumClass();
        try {
            this.codeMethod = enumClass.getMethod(annotation.method());
        } catch (NoSuchMethodException e) {
            // 注解配置了不存在的方法属于代码缺陷，初始化阶段快速失败
            throw new IllegalArgumentException(
                    "enum " + enumClass.getName() + " has no public method " + annotation.method(), e);
        }
    }

    /**
     * 校验字段值是否匹配枚举编码。
     *
     * @param value 待校验值
     * @param context 校验上下文
     * @return 合法返回 true
     */
    @Override
    public boolean isValid(Object value, ConstraintValidatorContext context) {
        // null 交给 @NotNull 等注解处理
        if (value == null) {
            return true;
        }
        // 仅接受 String 与 Number 类型的编码值
        if (!(value instanceof String) && !(value instanceof Number)) {
            return false;
        }
        String candidate = String.valueOf(value);
        // 遍历枚举常量匹配编码值
        for (Enum<?> constant : enumClass.getEnumConstants()) {
            try {
                Object code = codeMethod.invoke(constant);
                if (candidate.equals(String.valueOf(code))) {
                    return true;
                }
            } catch (ReflectiveOperationException e) {
                // 编码方法调用失败属于枚举实现错误，直接抛出便于排查
                throw new IllegalStateException(
                        "failed to read enum code via " + enumClass.getName() + "." + codeMethod.getName(), e);
            }
        }
        // 没有匹配到任何枚举编码
        return false;
    }
}
