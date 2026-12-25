package com.snail.platform.hrm.infrastructure.persistence.po.employee;

import com.snail.platform.hrm.infrastructure.persistence.po.common.AuditablePo;

import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDate;

/**
 * 有效期任职持久化对象，对应 hrm_employee_assignment；日期区间按半开区间 [validFrom,validTo) 解释。
 */
@TableName("hrm_employee_assignment")
public class AssignmentPo extends AuditablePo {

    /** 员工 ID。 */
    private Long employeeId;

    /** 雇佣关系 ID，必须与员工一致。 */
    private Long employmentId;

    /** 任职组织 ID。 */
    private Long orgId;

    /** 任职岗位 ID，岗位归属组织必须等于 orgId。 */
    private Long positionId;

    /** 是否主任职；公共接口只写入 1（true）。 */
    private Boolean isPrimary;

    /** 直接汇报经理的任职行 ID，可为空。 */
    private Long reportToAssignmentId;

    /** 任职生效日（含）。 */
    private LocalDate validFrom;

    /** 任职终止日（不含），空表示未关闭。 */
    private LocalDate validTo;

    public Long getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(Long employeeId) {
        this.employeeId = employeeId;
    }

    public Long getEmploymentId() {
        return employmentId;
    }

    public void setEmploymentId(Long employmentId) {
        this.employmentId = employmentId;
    }

    public Long getOrgId() {
        return orgId;
    }

    public void setOrgId(Long orgId) {
        this.orgId = orgId;
    }

    public Long getPositionId() {
        return positionId;
    }

    public void setPositionId(Long positionId) {
        this.positionId = positionId;
    }

    public Boolean getIsPrimary() {
        return isPrimary;
    }

    public void setIsPrimary(Boolean isPrimary) {
        this.isPrimary = isPrimary;
    }

    public Long getReportToAssignmentId() {
        return reportToAssignmentId;
    }

    public void setReportToAssignmentId(Long reportToAssignmentId) {
        this.reportToAssignmentId = reportToAssignmentId;
    }

    public LocalDate getValidFrom() {
        return validFrom;
    }

    public void setValidFrom(LocalDate validFrom) {
        this.validFrom = validFrom;
    }

    public LocalDate getValidTo() {
        return validTo;
    }

    public void setValidTo(LocalDate validTo) {
        this.validTo = validTo;
    }
}
