package com.snail.erp.approval.infrastructure.persistence.row;

/** IAM 组织快照目录查询行。 */
public class ApprovalDirectoryOrgRow {

    public Long orgId;
    public Long parentOrgId;
    public String orgType;
    public String code;
    public String orgName;
    public String materializedPath;
}
