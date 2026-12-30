package com.snail.erp.common.api.id;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 更新编号规则请求；仅名称与后续号段步长可修改。
 *
 * @param name 新名称
 * @param stepSize 新号段步长
 * @param version 提交时的乐观锁版本
 */
public record UpdateNumberRuleRequest(
        @NotBlank @Size(max = 128) String name,
        @NotNull @Min(1) @Max(10000) Integer stepSize,
        @NotNull @Min(0) Integer version) {
}
