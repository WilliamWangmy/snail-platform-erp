package com.snail.platform.iam.infrastructure.persistence.po.menu;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.framework.data.audit.NoAuditColumns;
import java.time.Instant;

/**
 * 角色-菜单授权持久化对象，对应 iam_role_menu（租户级）。
 *
 * <p>纯授权关系表：无业务列、无审计列、无逻辑删除与乐观锁，全量覆盖式维护。</p>
 */
@NoAuditColumns
@TableName("iam_role_menu")
public class MenuRolePo {

    /** 主键，数据库自增。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属租户 ID。 */
    private Long tenantId;

    /** 角色 ID（iam_role）。 */
    private Long roleId;

    /** 菜单 ID（iam_menu）。 */
    private Long menuId;

    /** 授权人账号 ID。 */
    private Long granterId;

    /** 授权时间（UTC）。 */
    private Instant grantTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public void setTenantId(Long tenantId) {
        this.tenantId = tenantId;
    }

    public Long getRoleId() {
        return roleId;
    }

    public void setRoleId(Long roleId) {
        this.roleId = roleId;
    }

    public Long getMenuId() {
        return menuId;
    }

    public void setMenuId(Long menuId) {
        this.menuId = menuId;
    }

    public Long getGranterId() {
        return granterId;
    }

    public void setGranterId(Long granterId) {
        this.granterId = granterId;
    }

    public Instant getGrantTime() {
        return grantTime;
    }

    public void setGrantTime(Instant grantTime) {
        this.grantTime = grantTime;
    }
}
