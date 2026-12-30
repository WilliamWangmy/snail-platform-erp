package com.snail.erp.approval.api.spi;

/** 身份端口：宿主覆盖认证来源时实现；默认由平台安全上下文提供。 */
public interface ApprovalIdentityPort {

    /** 当前操作人 ID。 */
    String currentUserId();

    /** 当前租户 ID。 */
    Long currentTenantId();

    /** 是否持有指定权限码。 */
    boolean hasPermission(String permissionCode);
}
