package com.snail.platform.hrm.infrastructure.persistence.po.change;

import com.snail.platform.hrm.infrastructure.persistence.po.common.AuditablePo;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;
import java.time.LocalDate;

/**
 * 已生效异动流水持久化对象，对应只追加表 hrm_employee_change；不存在更新/删除字段。
 */
@TableName("hrm_employee_change")
public class EmployeeChangePo {

    /** 主键，数据库自增。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属租户 ID。 */
    private Long tenantId;

    /** 员工 ID。 */
    private Long employeeId;

    /** 异动类型稳定编码。 */
    private String changeType;

    /** 异动生效日；离职为雇佣结束日。 */
    private LocalDate effectiveDate;

    /** 接口幂等键，租户内唯一。 */
    private String requestId;

    /** 异动前雇佣 ID，入职为空。 */
    private Long fromEmploymentId;

    /** 异动后雇佣 ID。 */
    private Long toEmploymentId;

    /** 异动前主任职 ID，入职为空。 */
    private Long fromPrimaryAssignmentId;

    /** 异动后主任职 ID，离职为空。 */
    private Long toPrimaryAssignmentId;

    /** 异动前雇佣状态编码。 */
    private String fromStatus;

    /** 异动后雇佣状态编码。 */
    private String toStatus;

    /** 异动原因编码。 */
    private String reasonCode;

    /** 操作人原始备注。 */
    private String remark;

    /** 操作人 ID，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private Long creatorId;

    /** 操作人姓名快照，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private String creatorName;

    /** 异动记录创建时间（UTC），由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private Instant createTime;

    /** 仅满足审计属性契约，异动表无更新人列，不参与持久化。 */
    @TableField(exist = false)
    private Long updaterId;

    /** 仅满足审计属性契约，异动表无更新时间列，不参与持久化。 */
    @TableField(exist = false)
    private Instant updateTime;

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

    public Long getUpdaterId() {
        return updaterId;
    }

    public void setUpdaterId(Long updaterId) {
        this.updaterId = updaterId;
    }

    public Instant getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(Instant updateTime) {
        this.updateTime = updateTime;
    }
}
