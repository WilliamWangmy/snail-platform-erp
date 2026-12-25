package com.snail.platform.hrm.infrastructure.persistence.row.employee;

import java.time.LocalDate;

/**
 * 员工有效任职分页查询行；状态为按查询日解释的雇佣状态编码。
 */
public class EmployeeSummaryRow {

    /** 员工 ID。 */
    private Long id;
    /** 工号。 */
    private String employeeNo;
    /** 员工姓名。 */
    private String name;
    /** 主任职组织 ID。 */
    private Long orgId;
    /** 主任职岗位 ID。 */
    private Long positionId;
    /** 有效雇佣 ID。 */
    private Long employmentId;
    /** 基准日雇佣状态编码。 */
    private String employmentStatus;
    /** 主任职生效日。 */
    private LocalDate validFrom;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getEmployeeNo() {
        return employeeNo;
    }

    public void setEmployeeNo(String employeeNo) {
        this.employeeNo = employeeNo;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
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

    public String getEmploymentStatus() {
        return employmentStatus;
    }

    public void setEmploymentStatus(String employmentStatus) {
        this.employmentStatus = employmentStatus;
    }

    public LocalDate getValidFrom() {
        return validFrom;
    }

    public void setValidFrom(LocalDate validFrom) {
        this.validFrom = validFrom;
    }
}
