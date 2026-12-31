package com.snail.platform.hrm.application.domain;

import java.time.LocalDate;

/**
 * 应用层雇佣关系数据，日期按半开区间解释。
 */
public class EmploymentData extends AuditableData {

    /** 员工 ID。 */
    private Long employeeId;
    /** 雇佣法人组织 ID。 */
    private Long legalEntityId;
    /** 雇佣类型编码。 */
    private String employmentType;
    /** 雇佣状态编码。 */
    private String employmentStatus;
    /** 计划试用期结束日。 */
    private LocalDate probationEndDate;
    /** 雇佣开始日。 */
    private LocalDate startDate;
    /** 雇佣结束日，空表示未结束。 */
    private LocalDate endDate;

    public Long getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(Long employeeId) {
        this.employeeId = employeeId;
    }

    public Long getLegalEntityId() {
        return legalEntityId;
    }

    public void setLegalEntityId(Long legalEntityId) {
        this.legalEntityId = legalEntityId;
    }

    public String getEmploymentType() {
        return employmentType;
    }

    public void setEmploymentType(String employmentType) {
        this.employmentType = employmentType;
    }

    public String getEmploymentStatus() {
        return employmentStatus;
    }

    public void setEmploymentStatus(String employmentStatus) {
        this.employmentStatus = employmentStatus;
    }

    public LocalDate getProbationEndDate() {
        return probationEndDate;
    }

    public void setProbationEndDate(LocalDate probationEndDate) {
        this.probationEndDate = probationEndDate;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }
}
