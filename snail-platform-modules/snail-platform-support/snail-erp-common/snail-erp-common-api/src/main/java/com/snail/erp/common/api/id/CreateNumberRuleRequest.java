package com.snail.erp.common.api.id;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * 创建编号规则请求。
 *
 * @param ruleCode 规则编码，创建后不可变
 * @param name 规则展示名称
 * @param bizType 业务类型稳定编码，仅分类展示
 * @param prefix 编号前缀，可为空
 * @param suffix 编号后缀，可为空
 * @param datePattern 日期段模板，可为空
 * @param seqLength 流水位数 1-20
 * @param resetCycle 重置周期 NONE/DAY/MONTH/YEAR
 * @param stepSize 号段步长 1-10000
 */
public record CreateNumberRuleRequest(
        @NotBlank @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,63}$") String ruleCode,
        @NotBlank @Size(max = 128) String name,
        @NotBlank @Size(max = 64) String bizType,
        @Size(max = 32) @Pattern(regexp = "^[A-Za-z0-9_-]*$") String prefix,
        @Size(max = 32) @Pattern(regexp = "^[A-Za-z0-9_-]*$") String suffix,
        @Size(max = 32) String datePattern,
        @NotNull @Min(1) @Max(20) Integer seqLength,
        @Pattern(regexp = "^(NONE|DAY|MONTH|YEAR)$") String resetCycle,
        @Min(1) @Max(10000) Integer stepSize) {
}
