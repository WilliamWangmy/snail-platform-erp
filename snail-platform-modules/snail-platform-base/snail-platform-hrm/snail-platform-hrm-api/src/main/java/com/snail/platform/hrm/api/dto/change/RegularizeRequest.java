package com.snail.platform.hrm.api.dto.change;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * 转正请求；仅允许试用期雇佣转为在职，生效日必须是业务日。
 *
 * @param employeeId 员工主键
 * @param effectiveDate 实际转正生效日
 * @param reasonCode 异动原因编码
 * @param remark 操作人原始备注
 */
public record RegularizeRequest(
        @NotNull(message = "{hrm.request.invalid}") @Positive(message = "{hrm.request.invalid}") Long employeeId,
        @NotNull(message = "{hrm.request.invalid}") LocalDate effectiveDate,
        @Size(max = 64, message = "{hrm.request.invalid}") String reasonCode,
        @Size(max = 500, message = "{hrm.request.invalid}") String remark) {
}
