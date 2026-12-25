package com.snail.platform.hrm.api.dto.organization;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * 移动组织请求；targetParentId 为显式可为空的字段，空值表示移动到根层级。
 *
 * @param version 当前组织行版本
 * @param targetParentId 目标上级组织 ID，可为空
 * @param sortOrder 新排序号，可为空保持原值
 */
public record OrganizationMoveRequest(
        @NotNull(message = "{hrm.request.invalid}") @Min(value = 0, message = "{hrm.request.invalid}") Integer version,
        @Positive(message = "{hrm.request.invalid}") Long targetParentId,
        @Min(value = 0, message = "{hrm.request.invalid}") Integer sortOrder) {
}
