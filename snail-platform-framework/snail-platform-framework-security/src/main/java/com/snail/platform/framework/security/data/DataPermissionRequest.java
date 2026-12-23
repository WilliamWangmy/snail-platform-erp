package com.snail.platform.framework.security.data;

import com.snail.platform.framework.security.principal.PlatformPrincipal;

/**
 * 数据权限判定请求。
 *
 * <p>由可信查询层从当前上下文构造，不能直接采用前端提交的过滤条件作为
 * 授权依据；资源与动作使用稳定的业务契约编码。</p>
 *
 * @param principal 不可变的可信主体
 * @param tenantId 当前租户 ID
 * @param legalEntityId 当前法人 ID
 * @param resource 资源契约编码
 * @param action 动作契约编码
 */
public record DataPermissionRequest(
        PlatformPrincipal principal,
        long tenantId,
        long legalEntityId,
        String resource,
        String action) {

    /**
     * 紧凑构造器：校验请求模型的完整性与合法性。
     */
    public DataPermissionRequest {
        if (principal == null) {
            throw new IllegalArgumentException("principal must not be null");
        }
        if (tenantId <= 0 || legalEntityId <= 0) {
            throw new IllegalArgumentException("tenantId and legalEntityId must be positive");
        }
        if (resource == null || resource.isBlank()) {
            throw new IllegalArgumentException("resource must not be blank");
        }
        if (action == null || action.isBlank()) {
            throw new IllegalArgumentException("action must not be blank");
        }
    }
}
