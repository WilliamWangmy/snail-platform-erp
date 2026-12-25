package com.snail.platform.hrm.infrastructure.persistence.po.position;

import com.snail.platform.hrm.infrastructure.persistence.po.common.AuditablePo;

import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 岗位主数据持久化对象，对应 hrm_position。
 */
@TableName("hrm_position")
public class PositionPo extends AuditablePo {

    /** 所属组织 ID，创建后不可变。 */
    private Long orgId;

    /** 岗位编码，租户内唯一且创建后不可变。 */
    private String code;

    /** 启停用状态稳定编码。 */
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
