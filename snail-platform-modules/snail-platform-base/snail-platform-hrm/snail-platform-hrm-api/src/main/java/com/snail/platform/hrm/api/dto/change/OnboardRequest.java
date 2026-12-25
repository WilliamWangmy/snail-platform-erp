package com.snail.platform.hrm.api.dto.change;

import com.snail.platform.hrm.api.dto.employee.ProfileInput;
import com.snail.platform.hrm.api.enums.employee.EmploymentType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * 首次入职请求；入职日期必须等于服务端业务日，敏感资料为可选项。
 *
 * @param effectiveDate 生效日（必须是业务日）
 * @param employeeNo 工号，保留业务大小写
 * @param name 规范姓名
 * @param legalEntityId 雇佣法人组织 ID
 * @param orgId 任职组织 ID
 * @param positionId 任职岗位 ID
 * @param employmentType 雇佣类型
 * @param probationEndDate 计划试用期结束日，必须晚于入职日
 * @param reportToAssignmentId 直接汇报经理任职 ID，可为空
 * @param reasonCode 异动原因编码
 * @param remark 操作人原始备注
 * @param profile 可选敏感资料
 */
public record OnboardRequest(
        @NotNull(message = "{hrm.request.invalid}") LocalDate effectiveDate,
        @NotBlank(message = "{hrm.request.invalid}") @Size(max = 64, message = "{hrm.request.invalid}") String employeeNo,
        @NotBlank(message = "{hrm.request.invalid}") @Size(max = 128, message = "{hrm.request.invalid}") String name,
        @NotNull(message = "{hrm.request.invalid}") @Positive(message = "{hrm.request.invalid}") Long legalEntityId,
        @NotNull(message = "{hrm.request.invalid}") @Positive(message = "{hrm.request.invalid}") Long orgId,
        @NotNull(message = "{hrm.request.invalid}") @Positive(message = "{hrm.request.invalid}") Long positionId,
        @NotNull(message = "{hrm.request.invalid}") EmploymentType employmentType,
        LocalDate probationEndDate,
        @Positive(message = "{hrm.request.invalid}") Long reportToAssignmentId,
        @Size(max = 64, message = "{hrm.request.invalid}") String reasonCode,
        @Size(max = 500, message = "{hrm.request.invalid}") String remark,
        @Valid ProfileInput profile) {
}
