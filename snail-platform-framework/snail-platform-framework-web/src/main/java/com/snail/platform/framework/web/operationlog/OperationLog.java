package com.snail.platform.framework.web.operationlog;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 操作日志注解：标注在写接口方法上，由 {@link OperationLogAspect} 自动留痕。
 *
 * <p>声明即记录：参数经掩码与截断后写入 detail，异常透传不吞，落库失败降级不影响业务。</p>
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface OperationLog {

    /**
     * 业务模块标识，如 hrm/iam/mdm。
     *
     * @return 模块标识
     */
    String module();

    /**
     * 动作标识，如 org:create。
     *
     * @return 动作标识
     */
    String action();

    /**
     * 操作目标类型，如 Organization/Account。
     *
     * @return 目标类型
     */
    String targetType() default "";

    /**
     * 目标 ID 的 SpEL 表达式；变量以 #a0、#a1… 引用方法参数，求值失败置空不影响记录。
     *
     * @return SpEL 表达式
     */
    String targetSpEL() default "";

    /**
     * 额外掩码字段名；默认掩码集合见 {@link OperationLogProperties#getMaskedKeys()}。
     *
     * @return 掩码字段名数组
     */
    String[] mask() default {};
}
