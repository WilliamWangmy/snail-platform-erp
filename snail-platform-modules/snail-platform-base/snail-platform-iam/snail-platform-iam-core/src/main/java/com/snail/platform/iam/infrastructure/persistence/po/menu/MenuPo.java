package com.snail.platform.iam.infrastructure.persistence.po.menu;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import java.time.Instant;

/**
 * 菜单主档持久化对象，对应 iam_menu（平台级表）。
 *
 * <p>不继承 AuditablePo：本表无租户列；保留审计五列、逻辑删除与乐观锁，
 * 审计填充由框架填充器按默认值兜底（平台级动作无安全上下文时落 0/空串）。</p>
 */
@TableName("iam_menu")
public class MenuPo {

    /** 主键，数据库自增。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 菜单编码，平台内唯一且创建后不可变。 */
    private String code;

    /** 父菜单 ID；根节点为 null。 */
    private Long parentId;

    /** 菜单显示名。 */
    private String name;

    /** 菜单类型（DIRECTORY/MENU/BUTTON）。 */
    private String menuType;

    /** 前端路由路径；DIRECTORY/MENU 必填。 */
    private String path;

    /** 前端组件标识；MENU 必填。 */
    private String component;

    /** 图标标识，可空。 */
    private String icon;

    /** 绑定的权限码；DIRECTORY 为空。 */
    private String permissionCode;

    /** 同级排序号，升序。 */
    private Integer sortOrder;

    /** 是否菜单栏可见：1 是/0 隐藏路由。 */
    private Integer visible;

    /** 启停状态（ENABLED/DISABLED）。 */
    private String status;

    /** 创建人 ID，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private Long creatorId;

    /** 创建人显示名快照，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private String creatorName;

    /** 创建时间（UTC），由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private Instant createTime;

    /** 最后更新人 ID，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updaterId;

    /** 最后更新时间（UTC），由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Instant updateTime;

    /** 逻辑删除标记，菜单不物理删除。 */
    @TableLogic
    private Integer deleted;

    /** 乐观锁版本号。 */
    @Version
    private Integer version;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public Long getParentId() {
        return parentId;
    }

    public void setParentId(Long parentId) {
        this.parentId = parentId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getMenuType() {
        return menuType;
    }

    public void setMenuType(String menuType) {
        this.menuType = menuType;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public String getComponent() {
        return component;
    }

    public void setComponent(String component) {
        this.component = component;
    }

    public String getIcon() {
        return icon;
    }

    public void setIcon(String icon) {
        this.icon = icon;
    }

    public String getPermissionCode() {
        return permissionCode;
    }

    public void setPermissionCode(String permissionCode) {
        this.permissionCode = permissionCode;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }

    public Integer getVisible() {
        return visible;
    }

    public void setVisible(Integer visible) {
        this.visible = visible;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Long getCreatorId() {
        return creatorId;
    }

    public void setCreatorId(Long creatorId) {
        this.creatorId = creatorId;
    }

    public String getCreatorName() {
        return creatorName;
    }

    public void setCreatorName(String creatorName) {
        this.creatorName = creatorName;
    }

    public Instant getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Instant createTime) {
        this.createTime = createTime;
    }

    public Long getUpdaterId() {
        return updaterId;
    }

    public void setUpdaterId(Long updaterId) {
        this.updaterId = updaterId;
    }

    public Instant getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(Instant updateTime) {
        this.updateTime = updateTime;
    }

    public Integer getDeleted() {
        return deleted;
    }

    public void setDeleted(Integer deleted) {
        this.deleted = deleted;
    }

    public Integer getVersion() {
        return version;
    }

    public void setVersion(Integer version) {
        this.version = version;
    }
}
