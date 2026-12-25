package com.snail.platform.hrm.api.dto.employee;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 员工规范姓名维护请求。
 *
 * @param version 当前员工行版本
 * @param name 新的规范姓名
 */
public record EmployeeUpdateRequest(
        @NotNull(message = "{hrm.request.invalid}") @Min(value = 0, message = "{hrm.request.invalid}") Integer version,
        @NotBlank(message = "{hrm.request.invalid}") @Size(max = 128, message = "{hrm.request.invalid}") String name) {
}
