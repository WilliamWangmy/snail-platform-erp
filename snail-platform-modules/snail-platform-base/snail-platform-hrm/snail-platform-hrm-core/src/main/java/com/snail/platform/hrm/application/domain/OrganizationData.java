package com.snail.platform.hrm.application.domain;

/**
 * 应用层组织主数据。
 */
public class OrganizationData extends AuditableData {

    /** 上级组织 ID，根节点为空。 */
    private Long parentId;
    /** 组织类型编码。 */
    private String orgType;
    /** 组织编码。 */
    private String code;
    /** 启停用状态编码。 */
    private String status;
    /** 同级排序号。 */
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
