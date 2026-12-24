package com.snail.platform.framework.security.permission;

import com.snail.platform.framework.security.principal.PlatformPrincipal;

/**
 * 资源实例级权限判定请求。
 *
 * <p>由可信业务入口从当前安全上下文构造，实例对象必须来自服务端查询或受信任输入，
 * 不能直接采用前端提交的过滤条件作为授权依据。资源实例权限必须在功能权限与租户边界
 * 校验之后执行，不能绕过二者。</p>
 *
 * @param principal 当前可信主体
 * @param tenantId 当前租户 ID，必须为正整数
 * @param legalEntityId 当前法人 ID，必须为正整数
 * @param resource 资源契约编码
 * @param action 动作契约编码
 * @param resourceInstance 待判定资源实例，由业务解释其归属与规则
 */
public record ResourceInstancePermissionRequest(
        PlatformPrincipal principal,
        long tenantId,
        long legalEntityId,
        String resource,
        String action,
        Object resourceInstance) {

    /**
     * 紧凑构造器：校验请求模型完整性。
     */
    public ResourceInstancePermissionRequest {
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
        if (resourceInstance == null) {
            throw new IllegalArgumentException("resourceInstance must not be null");
        }
    }
}
