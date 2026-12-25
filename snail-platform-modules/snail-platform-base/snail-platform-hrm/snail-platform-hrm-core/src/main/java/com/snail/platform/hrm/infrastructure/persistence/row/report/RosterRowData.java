package com.snail.platform.hrm.infrastructure.persistence.row.report;

import java.time.LocalDate;

/**
 * 某日花名册查询行；employmentStatus 为按查询日雇佣/异动事实推导的状态编码。
 */
public class RosterRowData {

    /** 员工 ID。 */
    private Long employeeId;
    /** 工号。 */
    private String employeeNo;
    /** 员工姓名。 */
    private String employeeName;
    /** 有效雇佣 ID。 */
    private Long employmentId;
    /** 雇佣法人组织 ID。 */
    private Long legalEntityId;
    /** 主任职组织 ID。 */
    private Long orgId;
    /** 主任职岗位 ID。 */
    private Long positionId;
    /** 汇报经理任职 ID。 */
    private Long reportToAssignmentId;
    /** 雇佣开始日。 */
    private LocalDate startDate;
    /** 基准日雇佣状态编码。 */
    private String employmentStatus;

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

    public Long getEmploymentId() {
        return employmentId;
    }

    public void setEmploymentId(Long employmentId) {
        this.employmentId = employmentId;
    }

    public Long getLegalEntityId() {
        return legalEntityId;
    }

    public void setLegalEntityId(Long legalEntityId) {
        this.legalEntityId = legalEntityId;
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

    public Long getReportToAssignmentId() {
        return reportToAssignmentId;
    }

    public void setReportToAssignmentId(Long reportToAssignmentId) {
        this.reportToAssignmentId = reportToAssignmentId;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public String getEmploymentStatus() {
        return employmentStatus;
    }

    public void setEmploymentStatus(String employmentStatus) {
        this.employmentStatus = employmentStatus;
    }
}
