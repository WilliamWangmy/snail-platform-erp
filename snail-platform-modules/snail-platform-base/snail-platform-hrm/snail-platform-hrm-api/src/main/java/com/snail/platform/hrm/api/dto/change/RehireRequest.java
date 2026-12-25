package com.snail.platform.hrm.api.dto.change;

import com.snail.platform.hrm.api.enums.employee.EmploymentType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * 再次入职请求；复用既有员工主体与工号，新建雇佣与主任职，不重复传入敏感资料。
 *
 * @param employeeId 已有员工主键
 * @param effectiveDate 入职生效日（必须是业务日）
 * @param legalEntityId 雇佣法人组织 ID
 * @param orgId 任职组织 ID
 * @param positionId 任职岗位 ID
 * @param employmentType 雇佣类型
 * @param probationEndDate 计划试用期结束日，可为空
 * @param reportToAssignmentId 直接汇报经理任职 ID，可为空
 * @param reasonCode 异动原因编码
 * @param remark 操作人原始备注
 */
public record RehireRequest(
        @NotNull(message = "{hrm.request.invalid}") @Positive(message = "{hrm.request.invalid}") Long employeeId,
        @NotNull(message = "{hrm.request.invalid}") LocalDate effectiveDate,
        @NotNull(message = "{hrm.request.invalid}") @Positive(message = "{hrm.request.invalid}") Long legalEntityId,
        @NotNull(message = "{hrm.request.invalid}") @Positive(message = "{hrm.request.invalid}") Long orgId,
        @NotNull(message = "{hrm.request.invalid}") @Positive(message = "{hrm.request.invalid}") Long positionId,
        @NotNull(message = "{hrm.request.invalid}") EmploymentType employmentType,
        LocalDate probationEndDate,
        @Positive(message = "{hrm.request.invalid}") Long reportToAssignmentId,
        @Size(max = 64, message = "{hrm.request.invalid}") String reasonCode,
        @Size(max = 500, message = "{hrm.request.invalid}") String remark) {
}
