package com.snail.platform.framework.security.permission;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 显式声明接口无需功能权限校验，仅用于公共或认证自助接口。
 *
 * <p>未声明 {@link RequiresPermission} 且未标注本注解的业务接口按失败关闭处理，
 * 避免遗漏权限声明时被默认放行；认证与许可路径仍由安全链控制。</p>
 */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE})
public @interface NoPermissionRequired {
}
