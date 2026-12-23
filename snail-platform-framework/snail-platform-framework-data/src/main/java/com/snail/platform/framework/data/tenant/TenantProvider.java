package com.snail.platform.framework.data.tenant;

/**
 * 可信租户上下文 SPI。适配层返回当前已认证请求或受控任务绑定的租户 ID，本模块不解析任何请求字段。
 */
@FunctionalInterface
public interface TenantProvider {

    /**
     * 获取当前可信租户 ID。
     *
     * @return 正整数租户 ID；缺失时可返回 null，由数据层拒绝受保护表访问
     */
    Long currentTenantId();
}
