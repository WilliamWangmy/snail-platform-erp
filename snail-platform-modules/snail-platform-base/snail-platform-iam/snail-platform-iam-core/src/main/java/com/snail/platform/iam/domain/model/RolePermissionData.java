package com.snail.platform.iam.domain.model;

/**
 * 角色权限关联领域数据。
 */
public class RolePermissionData extends AuditableData {

    private Long roleId;
    private String permissionCode;

    public Long getRoleId() { return roleId; }
    public void setRoleId(Long roleId) { this.roleId = roleId; }
    public String getPermissionCode() { return permissionCode; }
    public void setPermissionCode(String permissionCode) { this.permissionCode = permissionCode; }
}
