package com.snail.platform.hrm.application.domain;

/**
 * 应用层岗位主数据。
 */
public class PositionData extends AuditableData {

    /** 所属组织 ID。 */
    private Long orgId;
    /** 岗位编码。 */
    private String code;
    /** 启停用状态编码。 */
    private String status;
    /** 组织内排序号。 */
    private Integer sortOrder;

    public Long getOrgId() {
        return orgId;
    }

    public void setOrgId(Long orgId) {
        this.orgId = orgId;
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
