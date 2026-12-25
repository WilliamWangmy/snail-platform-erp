package com.snail.platform.hrm.infrastructure.persistence.row.report;

import java.time.LocalDate;

/**
 * 试用期到期清单查询行。
 */
public class ProbationDueRowData {

    /** 员工 ID。 */
    private Long employeeId;
    /** 工号。 */
    private String employeeNo;
    /** 员工姓名。 */
    private String employeeName;
    /** 主任职组织 ID。 */
    private Long orgId;
    /** 主任职岗位 ID。 */
    private Long positionId;
    /** 雇佣 ID。 */
    private Long employmentId;
    /** 雇佣开始日。 */
    private LocalDate startDate;
    /** 计划试用期结束日。 */
    private LocalDate probationEndDate;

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

    public Long getEmploymentId() {
        return employmentId;
    }

    public void setEmploymentId(Long employmentId) {
        this.employmentId = employmentId;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getProbationEndDate() {
        return probationEndDate;
    }

    public void setProbationEndDate(LocalDate probationEndDate) {
        this.probationEndDate = probationEndDate;
    }
}
