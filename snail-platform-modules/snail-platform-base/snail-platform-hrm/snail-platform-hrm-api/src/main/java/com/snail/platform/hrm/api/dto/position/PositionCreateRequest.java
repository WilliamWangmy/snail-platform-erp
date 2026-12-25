package com.snail.platform.hrm.api.dto.position;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.Map;

/**
 * 新建岗位请求；岗位归属组织创建后不可变。
 *
 * @param orgId 所属组织 ID
 * @param code 岗位编码
 * @param names 官方名称映射，至少一项
 * @param sortOrder 组织内排序号，默认 0
 */
public record PositionCreateRequest(
        @NotNull(message = "{hrm.request.invalid}") @Positive(message = "{hrm.request.invalid}") Long orgId,
        @NotBlank(message = "{hrm.request.invalid}") @Size(max = 64, message = "{hrm.request.invalid}") String code,
        @NotEmpty(message = "{hrm.request.invalid}") Map<String, String> names,
        @Min(value = 0, message = "{hrm.request.invalid}") Integer sortOrder) {
}
