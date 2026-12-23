package com.snail.platform.framework.data.tenant;

import com.snail.platform.framework.data.audit.AuditActor;

/**
 * 受控跨租户访问的授权 SPI，由安全域提供；只有明确授权目标租户集合的操作者可进入数据层执行。
 */
@FunctionalInterface
public interface TenantAccessAuthorizer {

    /**
     * 判断可信操作者是否已获授权访问目标租户。
     *
     * @param actor 当前可信操作者
     * @param tenantId 目标租户 ID
     * @return 已授权返回 true；未实现或未授权时数据层拒绝执行
     */
    boolean canAccess(AuditActor actor, long tenantId);
}
