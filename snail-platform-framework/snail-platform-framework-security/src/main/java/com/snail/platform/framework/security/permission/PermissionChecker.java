package com.snail.platform.framework.security.permission;

import java.util.Collection;

/**
 * 编程式功能权限检查器。
 *
 * <p>按已认证主体的 permissions 集合精确匹配，不设隐式超级管理员，
 * 不支持通配授权或从角色名推导权限；权限集合为空、缺少所需权限或
 * 判断失败时一律拒绝。</p>
 */
public interface PermissionChecker {

    /**
     * 判断当前主体是否持有指定权限码；空白码一律视为不持有。
     *
     * @param permissionCode 权限码
     * @return 持有返回 true
     */
    boolean hasPermission(String permissionCode);

    /**
     * 判断当前主体是否持有全部权限码；空集合返回 false。
     *
     * @param permissionCodes 所需权限码集合
     * @return 全部持有返回 true
     */
    boolean hasAllPermissions(Collection<String> permissionCodes);
}
