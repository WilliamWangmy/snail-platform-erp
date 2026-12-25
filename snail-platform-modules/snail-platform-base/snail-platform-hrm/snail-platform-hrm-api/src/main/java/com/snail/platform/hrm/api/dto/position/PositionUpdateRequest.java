package com.snail.platform.hrm.api.dto.position;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

/**
 * 修改岗位基本信息请求；只允许维护名称与排序，orgId、code、status 不可修改。
 *
 * @param version 当前岗位行版本
 * @param names 需要增量维护的名称映射，可为空
 * @param sortOrder 新排序号，可为空
 */
public record PositionUpdateRequest(
        @NotNull(message = "{hrm.request.invalid}") @Min(value = 0, message = "{hrm.request.invalid}") Integer version,
        Map<String, String> names,
        @Min(value = 0, message = "{hrm.request.invalid}") Integer sortOrder) {
}
