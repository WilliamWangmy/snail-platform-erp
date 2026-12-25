package com.snail.platform.hrm.api.dto.common;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * 携带乐观锁版本的启停用请求。
 *
 * @param version 当前行版本
 */
public record VersionRequest(
        @NotNull(message = "{hrm.request.invalid}") @Min(value = 0, message = "{hrm.request.invalid}") Integer version) {
}
