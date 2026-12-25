package com.snail.platform.hrm.api.dto.organization;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

/**
 * 修改组织基本信息请求；只允许维护名称与排序，code、parentId、status、orgType 不在此接口修改。
 *
 * @param version 当前组织行版本
 * @param names 需要增量维护的名称映射，可为空
 * @param sortOrder 新排序号，可为空
 */
public record OrganizationUpdateRequest(
        @NotNull(message = "{hrm.request.invalid}") @Min(value = 0, message = "{hrm.request.invalid}") Integer version,
        Map<String, String> names,
        @Min(value = 0, message = "{hrm.request.invalid}") Integer sortOrder) {
}
