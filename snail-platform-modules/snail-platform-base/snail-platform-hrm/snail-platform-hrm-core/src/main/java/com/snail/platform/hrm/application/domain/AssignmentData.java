package com.snail.platform.hrm.application.domain;

import java.time.LocalDate;

/**
 * 应用层有效期任职数据，日期按半开区间解释。
 */
public class AssignmentData extends AuditableData {

    /** 员工 ID。 */
    private Long employeeId;
    /** 雇佣关系 ID。 */
    private Long employmentId;
    /** 任职组织 ID。 */
    private Long orgId;
    /** 任职岗位 ID。 */
    private Long positionId;
    /** 是否主任职。 */
    private Boolean isPrimary;
    /** 直接汇报经理任职 ID。 */
    private Long reportToAssignmentId;
    /** 任职生效日。 */
    private LocalDate validFrom;
    /** 任职终止日，空表示未关闭。 */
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
