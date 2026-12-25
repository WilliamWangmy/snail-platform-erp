package com.snail.platform.hrm.infrastructure.persistence.row.report;

/**
 * 组织在职人数聚合查询行。
 */
public class OrgHeadcountData {

    /** 组织 ID。 */
    private Long orgId;
    /** 有效主任职员工数。 */
    private Long headcount;

    public Long getOrgId() {
        return orgId;
    }

    public void setOrgId(Long orgId) {
        this.orgId = orgId;
    }

    public Long getHeadcount() {
        return headcount;
    }

    public void setHeadcount(Long headcount) {
        this.headcount = headcount;
    }
}
