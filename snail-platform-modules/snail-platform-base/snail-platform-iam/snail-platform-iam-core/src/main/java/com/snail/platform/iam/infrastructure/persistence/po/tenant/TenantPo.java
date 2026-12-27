package com.snail.platform.iam.infrastructure.persistence.po.tenant;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;

/**
 * 租户持久化对象，对应 iam_tenant（平台级表，无租户列，已退出租户拦截器）。
 */
@TableName("iam_tenant")
public class TenantPo {

    /** 主键，数据库自增。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 租户编码，全局唯一，登录消歧与模式发现按此定位。 */
    private String code;

    /** 租户显示名。 */
    private String name;

    /** 默认法人 ID，账号无主法人绑定时签发令牌回退使用。 */
    private Long defaultLegalEntityId;

    /** 默认发行方编码。 */
    private String defaultIssuerCode;

    /** 状态（ENABLED/DISABLED）。 */
    private String status;

    /** 是否允许账号密码本地登录：1=允许，0=仅 SSO。 */
    private Integer localLoginEnabled;

    /** 创建人 ID，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private Long creatorId;

    /** 创建人显示名，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private String creatorName;

    /** 创建时间，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private java.time.Instant createTime;

    /** 更新人 ID，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updaterId;

    /** 更新时间，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private java.time.Instant updateTime;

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

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Long getDefaultLegalEntityId() {
        return defaultLegalEntityId;
    }

    public void setDefaultLegalEntityId(Long defaultLegalEntityId) {
        this.defaultLegalEntityId = defaultLegalEntityId;
    }

    public String getDefaultIssuerCode() {
        return defaultIssuerCode;
    }

    public void setDefaultIssuerCode(String defaultIssuerCode) {
        this.defaultIssuerCode = defaultIssuerCode;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Integer getLocalLoginEnabled() {
        return localLoginEnabled;
    }

    public void setLocalLoginEnabled(Integer localLoginEnabled) {
        this.localLoginEnabled = localLoginEnabled;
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

    public java.time.Instant getCreateTime() {
        return createTime;
    }

    public void setCreateTime(java.time.Instant createTime) {
        this.createTime = createTime;
    }

    public Long getUpdaterId() {
        return updaterId;
    }

    public void setUpdaterId(Long updaterId) {
        this.updaterId = updaterId;
    }

    public java.time.Instant getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(java.time.Instant updateTime) {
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
