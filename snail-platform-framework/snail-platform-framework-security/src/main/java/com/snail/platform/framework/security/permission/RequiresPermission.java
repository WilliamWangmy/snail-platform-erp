package com.snail.platform.framework.security.permission;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 功能权限码声明注解。
 *
 * <p>业务接口必须声明所需权限码，由权限检查器对已认证主体的
 * permissions 集合做精确匹配；权限码由业务 API 契约定义并经 IAM 下发，
 * 不得硬编码角色名代替权限码。同时标注方法与类时以方法声明为准；
 * 本注解可作为元注解组合使用，拦截器会沿方法/类的继承层级与接口查找合并后的声明。</p>
 */
@Documented
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresPermission {

    /**
     * 所需权限码集合；全部满足才放行，显式空集按失败关闭拒绝。
     *
     * @return 权限码数组
     */
    String[] value();
}
