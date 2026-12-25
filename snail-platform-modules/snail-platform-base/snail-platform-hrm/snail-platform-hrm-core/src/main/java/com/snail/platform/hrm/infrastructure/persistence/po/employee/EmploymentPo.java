package com.snail.platform.hrm.infrastructure.persistence.po.employee;

import com.snail.platform.hrm.infrastructure.persistence.po.common.AuditablePo;

import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDate;

/**
 * 雇佣关系持久化对象，对应 hrm_employment；日期区间按半开区间 [startDate,endDate) 解释。
 */
@TableName("hrm_employment")
public class EmploymentPo extends AuditablePo {

    /** 员工 ID。 */
    private Long employeeId;

    /** 雇佣法人组织 ID，必须为 LEGAL_ENTITY。 */
    private Long legalEntityId;

    /** 雇佣类型稳定编码。 */
    private String employmentType;

    /** 雇佣状态稳定编码。 */
    private String employmentStatus;

    /** 计划试用期结束日，可空；转正不改写此字段。 */
    private LocalDate probationEndDate;

    /** 雇佣开始日（含）。 */
    private LocalDate startDate;

    /** 雇佣结束日（不含），空表示未结束。 */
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
