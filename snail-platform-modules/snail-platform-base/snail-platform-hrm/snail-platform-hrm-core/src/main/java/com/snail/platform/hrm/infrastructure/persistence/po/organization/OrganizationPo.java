package com.snail.platform.hrm.infrastructure.persistence.po.organization;

import com.snail.platform.hrm.infrastructure.persistence.po.common.AuditablePo;

import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 组织主数据持久化对象，对应 hrm_organization。
 */
@TableName("hrm_organization")
public class OrganizationPo extends AuditablePo {

    /** 上级组织 ID，根节点为空。 */
    private Long parentId;

    /** 组织类型稳定编码。 */
    private String orgType;

    /** 组织编码，租户内唯一且创建后不可变。 */
    private String code;

    /** 启停用状态稳定编码。 */
    private String status;

    /** 同级排序号，越小越靠前。 */
    private Integer sortOrder;

    public Long getParentId() {
        return parentId;
    }

    public void setParentId(Long parentId) {
        this.parentId = parentId;
    }

    public String getOrgType() {
        return orgType;
    }

    public void setOrgType(String orgType) {
        this.orgType = orgType;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }
}
