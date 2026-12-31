package com.snail.platform.hrm.application.domain;

import java.time.Instant;
import java.time.LocalDate;

/**
 * 应用层异动流水数据；流水只追加，仅保留创建审计字段。
 */
public class EmployeeChangeData {

    /** 主键。 */
    private Long id;
    /** 租户 ID。 */
    private Long tenantId;
    /** 员工 ID。 */
    private Long employeeId;
    /** 异动类型编码。 */
    private String changeType;
    /** 异动生效日。 */
    private LocalDate effectiveDate;
    /** 幂等键。 */
    private String requestId;
    /** 异动前雇佣 ID。 */
    private Long fromEmploymentId;
    /** 异动后雇佣 ID。 */
    private Long toEmploymentId;
    /** 异动前主任职 ID。 */
    private Long fromPrimaryAssignmentId;
    /** 异动后主任职 ID。 */
    private Long toPrimaryAssignmentId;
    /** 异动前雇佣状态编码。 */
    private String fromStatus;
    /** 异动后雇佣状态编码。 */
    private String toStatus;
    /** 原因编码。 */
    private String reasonCode;
    /** 备注。 */
    private String remark;
    /** 操作人 ID。 */
    private Long creatorId;
    /** 操作人姓名快照。 */
    private String creatorName;
    /** 创建时间。 */
    private Instant createTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getTenantId() {
        return tenantId;
    }

    public void setTenantId(Long tenantId) {
        this.tenantId = tenantId;
    }

    public Long getEmployeeId() {
        return employeeId;
    }

    public void setEmployeeId(Long employeeId) {
        this.employeeId = employeeId;
    }

    public String getChangeType() {
        return changeType;
    }

    public void setChangeType(String changeType) {
        this.changeType = changeType;
    }

    public LocalDate getEffectiveDate() {
        return effectiveDate;
    }

    public void setEffectiveDate(LocalDate effectiveDate) {
        this.effectiveDate = effectiveDate;
    }

    public String getRequestId() {
        return requestId;
    }

    public void setRequestId(String requestId) {
        this.requestId = requestId;
    }

    public Long getFromEmploymentId() {
        return fromEmploymentId;
    }

    public void setFromEmploymentId(Long fromEmploymentId) {
        this.fromEmploymentId = fromEmploymentId;
    }

    public Long getToEmploymentId() {
        return toEmploymentId;
    }

    public void setToEmploymentId(Long toEmploymentId) {
        this.toEmploymentId = toEmploymentId;
    }

    public Long getFromPrimaryAssignmentId() {
        return fromPrimaryAssignmentId;
    }

    public void setFromPrimaryAssignmentId(Long fromPrimaryAssignmentId) {
        this.fromPrimaryAssignmentId = fromPrimaryAssignmentId;
    }

    public Long getToPrimaryAssignmentId() {
        return toPrimaryAssignmentId;
    }

    public void setToPrimaryAssignmentId(Long toPrimaryAssignmentId) {
        this.toPrimaryAssignmentId = toPrimaryAssignmentId;
    }

    public String getFromStatus() {
        return fromStatus;
    }

    public void setFromStatus(String fromStatus) {
        this.fromStatus = fromStatus;
    }

    public String getToStatus() {
        return toStatus;
    }

    public void setToStatus(String toStatus) {
        this.toStatus = toStatus;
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

    public Long getCreatorId() {
        return creatorId;
    }

    public void setCreatorId(Long creatorId) {
        this.creatorId = creatorId;
    }

    public String getCreatorName() {
        return creatorName;
    }

    public void setCreatorName(String creatorName) {
        this.creatorName = creatorName;
    }

    public Instant getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Instant createTime) {
        this.createTime = createTime;
    }
}
