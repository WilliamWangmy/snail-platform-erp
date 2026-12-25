package com.snail.platform.hrm.api.dto.change;

import com.snail.platform.hrm.api.enums.employee.EmploymentType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * 调动请求；reportToAssignmentId 键必须显式出现在 JSON 中，可显式传 null 表示无上级。
 */
public class TransferRequest {

    /** 员工 ID。 */
    @NotNull(message = "{hrm.request.invalid}")
    @Positive(message = "{hrm.request.invalid}")
    private Long employeeId;

    /** 调动生效日，必须等于当前业务日。 */
    @NotNull(message = "{hrm.request.invalid}")
    private LocalDate effectiveDate;

    /** 目标雇佣法人组织 ID。 */
    @NotNull(message = "{hrm.request.invalid}")
    @Positive(message = "{hrm.request.invalid}")
    private Long targetLegalEntityId;

    /** 目标任职组织 ID。 */
    @NotNull(message = "{hrm.request.invalid}")
    @Positive(message = "{hrm.request.invalid}")
    private Long targetOrgId;

    /** 目标任职岗位 ID。 */
    @NotNull(message = "{hrm.request.invalid}")
    @Positive(message = "{hrm.request.invalid}")
    private Long targetPositionId;

    /** 目标汇报经理任职 ID，可显式传 null 表示无上级。 */
    @Positive(message = "{hrm.request.invalid}")
    private Long reportToAssignmentId;

    /** 异动原因编码。 */
    @Size(max = 64, message = "{hrm.request.invalid}")
    private String reasonCode;

    /** 操作人原始备注。 */
    @Size(max = 500, message = "{hrm.request.invalid}")
    private String remark;

    /** 标记 JSON 中是否提供了 reportToAssignmentId 键，用于区分缺字段与显式 null。 */
    private boolean reportToAssignmentIdProvided;

    /**
     * 兼容 Jackson 默认构造的反序列化。
     */
    public TransferRequest() {
    }

    /**
     * 业务测试便捷构造器；显式提供汇报经理字段，不作为 JSON 反序列化构造器。
     */
    @com.fasterxml.jackson.annotation.JsonCreator(mode = com.fasterxml.jackson.annotation.JsonCreator.Mode.DISABLED)
    public TransferRequest(Long employeeId, LocalDate effectiveDate, Long targetLegalEntityId, Long targetOrgId,
                           Long targetPositionId, Long reportToAssignmentId, String reasonCode, String remark) {
        this.employeeId = employeeId;
        this.effectiveDate = effectiveDate;
        this.targetLegalEntityId = targetLegalEntityId;
        this.targetOrgId = targetOrgId;
        this.targetPositionId = targetPositionId;
        setReportToAssignmentId(reportToAssignmentId);
        this.reasonCode = reasonCode;
        this.remark = remark;
    }

    public Long getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(Long employeeId) {
        this.employeeId = employeeId;
    }

    public LocalDate getEffectiveDate() {
        return effectiveDate;
    }

    public void setEffectiveDate(LocalDate effectiveDate) {
        this.effectiveDate = effectiveDate;
    }

    public Long getTargetLegalEntityId() {
        return targetLegalEntityId;
    }

    public void setTargetLegalEntityId(Long targetLegalEntityId) {
        this.targetLegalEntityId = targetLegalEntityId;
    }

    public Long getTargetOrgId() {
        return targetOrgId;
    }

    public void setTargetOrgId(Long targetOrgId) {
        this.targetOrgId = targetOrgId;
    }

    public Long getTargetPositionId() {
        return targetPositionId;
    }

    public void setTargetPositionId(Long targetPositionId) {
        this.targetPositionId = targetPositionId;
    }

    public Long getReportToAssignmentId() {
        return reportToAssignmentId;
    }

    /**
     * 显式字段 setter；即使传入 null 也记录字段已出现。
     *
     * @param reportToAssignmentId 汇报经理任职 ID，可为 null
     */
    public void setReportToAssignmentId(Long reportToAssignmentId) {
        this.reportToAssignmentId = reportToAssignmentId;
        this.reportToAssignmentIdProvided = true;
    }

    /**
     * 判断请求体是否显式包含 reportToAssignmentId 键；不参与 JSON 序列化。
     *
     * @return 已显式提供（值可为 null）返回 true
     */
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isReportToAssignmentIdProvided() {
        return reportToAssignmentIdProvided;
    }

    public String getReasonCode() {
        return reasonCode;
    }

    public void setReasonCode(String reasonCode) {
        this.reasonCode = reasonCode;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }

    /**
     * 创建测试用完整目标字段的请求对象。
     *
     * @param employeeId 员工 ID
     * @param effectiveDate 生效日
     * @param targetLegalEntityId 目标法人
     * @param targetOrgId 目标组织
     * @param targetPositionId 目标岗位
     * @param employmentType 目标雇佣类型（预留调用一致性）
     * @param reportToAssignmentId 汇报经理
     * @return 调动请求
     */
    public static TransferRequest of(Long employeeId, LocalDate effectiveDate, Long targetLegalEntityId,
                                     Long targetOrgId, Long targetPositionId, EmploymentType employmentType,
                                     Long reportToAssignmentId) {
        return new TransferRequest(employeeId, effectiveDate, targetLegalEntityId, targetOrgId, targetPositionId,
                reportToAssignmentId, null, null);
    }
}
