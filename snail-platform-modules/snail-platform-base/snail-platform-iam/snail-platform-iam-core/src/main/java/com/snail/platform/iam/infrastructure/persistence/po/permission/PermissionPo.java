package com.snail.platform.iam.infrastructure.persistence.po.permission;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import java.time.Instant;

/**
 * 全域权限码注册持久化对象，对应 iam_permission；平台表，不带 tenant_id。
 *
 * <p>列名与 DDL 严格对齐：权限码列名为 {@code code}（非 permission_code），
 * domain/resource/action 为 NOT NULL 三段式拆解列，由服务层解析权限码写入。</p>
 */
@TableName("iam_permission")
public class PermissionPo {

    /** 主键，数据库自增。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 全域唯一权限码，三段式，创建后不可改；DDL 列名 code。 */
    @TableField("code")
    private String permissionCode;

    /** 业务域，如 hrm/finance/mdm；由权限码第一段解析。 */
    private String domain;

    /** 资源，如 org/employee；由权限码第二段解析。 */
    private String resource;

    /** 动作，如 view/create/update/delete/approve；由权限码第三段解析。 */
    private String action;

    /** 用途说明，可空。 */
    private String description;

    /** 启停状态（ENABLED/DISABLED）。 */
    private String status;

    /** 创建人 ID，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private Long creatorId;

    /** 创建人姓名快照，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private String creatorName;

    /** 注册时间（UTC），由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private Instant createTime;

    /** 最后更新人 ID，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updaterId;

    /** 最后更新时间（UTC），由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Instant updateTime;

    /** 逻辑删除标记。 */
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

    public String getPermissionCode() {
        return permissionCode;
    }

    public void setPermissionCode(String permissionCode) {
        this.permissionCode = permissionCode;
    }

    public String getDomain() {
        return domain;
    }

    public void setDomain(String domain) {
        this.domain = domain;
    }

    public String getResource() {
        return resource;
    }

    public void setResource(String resource) {
        this.resource = resource;
    }

    public String getAction() {
        return action;
    }

    public void setAction(String action) {
        this.action = action;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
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
