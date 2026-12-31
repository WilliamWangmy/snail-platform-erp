package com.snail.platform.iam.domain.model;

import java.time.Instant;

/**
 * 角色菜单授权领域数据。
 */
public class MenuRoleData {

    private Long id;
    private Long tenantId;
    private Long roleId;
    private Long menuId;
    private Long granterId;
    private Instant grantTime;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public Long getRoleId() { return roleId; }
    public void setRoleId(Long roleId) { this.roleId = roleId; }
    public Long getMenuId() { return menuId; }
    public void setMenuId(Long menuId) { this.menuId = menuId; }
    public Long getGranterId() { return granterId; }
    public void setGranterId(Long granterId) { this.granterId = granterId; }
    public Instant getGrantTime() { return grantTime; }
    public void setGrantTime(Instant grantTime) { this.grantTime = grantTime; }
}
