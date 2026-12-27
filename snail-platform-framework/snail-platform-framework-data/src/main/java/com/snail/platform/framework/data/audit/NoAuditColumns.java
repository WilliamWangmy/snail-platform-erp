package com.snail.platform.framework.data.audit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标注实体不携带审计公共列（如审计日志、Outbox 等只追加表）。
 *
 * <p>审计实体守卫对完全未声明审计属性的实体默认 fail-closed（防止静默落入数据库
 * 默认值冒充可信审计）；确无审计列的日志型实体必须用本注解显式声明豁免。</p>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface NoAuditColumns {
}
