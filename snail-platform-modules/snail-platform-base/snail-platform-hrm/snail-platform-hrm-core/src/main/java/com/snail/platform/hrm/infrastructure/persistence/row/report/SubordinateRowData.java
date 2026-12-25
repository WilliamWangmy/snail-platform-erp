package com.snail.platform.hrm.infrastructure.persistence.row.report;

import java.time.LocalDate;

/**
 * 经理任职直接下属分页查询行。
 */
public class SubordinateRowData {

    /** 下属员工 ID。 */
    private Long employeeId;
    /** 工号。 */
    private String employeeNo;
    /** 员工姓名。 */
    private String employeeName;
    /** 下属任职 ID。 */
    private Long assignmentId;
    /** 任职组织 ID。 */
    private Long orgId;
    /** 任职岗位 ID。 */
    private Long positionId;
    /** 任职生效日。 */
    private LocalDate validFrom;
    /** 直接汇报经理任职 ID。 */
    private Long reportToAssignmentId;

    public Long getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(Long employeeId) {
        this.employeeId = employeeId;
    }

    public String getEmployeeNo() {
        return employeeNo;
    }

    public void setEmployeeNo(String employeeNo) {
        this.employeeNo = employeeNo;
    }

    public String getEmployeeName() {
        return employeeName;
    }

    public void setEmployeeName(String employeeName) {
        this.employeeName = employeeName;
    }

    public Long getAssignmentId() {
        return assignmentId;
    }

    public void setAssignmentId(Long assignmentId) {
        this.assignmentId = assignmentId;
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

    public LocalDate getValidFrom() {
        return validFrom;
    }

    public void setValidFrom(LocalDate validFrom) {
        this.validFrom = validFrom;
    }

    public Long getReportToAssignmentId() {
        return reportToAssignmentId;
    }

    public void setReportToAssignmentId(Long reportToAssignmentId) {
        this.reportToAssignmentId = reportToAssignmentId;
    }
}
