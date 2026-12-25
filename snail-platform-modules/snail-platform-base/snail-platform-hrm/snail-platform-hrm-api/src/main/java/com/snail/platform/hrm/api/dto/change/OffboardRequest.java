package com.snail.platform.hrm.api.dto.change;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * 离职请求；最后工作日必须是业务日，雇佣结束日与流水生效日为次日。
 *
 * @param employeeId 员工主键
 * @param lastWorkingDate 最后工作日
 * @param reasonCode 异动原因编码
 * @param remark 操作人原始备注
 */
public record OffboardRequest(
        @NotNull(message = "{hrm.request.invalid}") @Positive(message = "{hrm.request.invalid}") Long employeeId,
        @NotNull(message = "{hrm.request.invalid}") LocalDate lastWorkingDate,
        @Size(max = 64, message = "{hrm.request.invalid}") String reasonCode,
        @Size(max = 500, message = "{hrm.request.invalid}") String remark) {
}
