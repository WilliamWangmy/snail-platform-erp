package com.snail.erp.common.api.id;

import java.time.Instant;

/**
 * 编号规则视图。
 *
 * @param id 规则主键
 * @param ruleCode 规则编码
 * @param name 名称
 * @param bizType 业务类型编码
 * @param prefix 前缀
 * @param suffix 后缀
 * @param datePattern 日期模板
 * @param seqLength 流水位数
 * @param resetCycle 重置周期
 * @param stepSize 号段步长
 * @param status 状态 ENABLED/DISABLED
 * @param version 乐观锁版本
 * @param createTime 创建时间 UTC
 * @param updateTime 更新时间 UTC
 */
public record NumberRuleDto(
        Long id,
        String ruleCode,
        String name,
        String bizType,
        String prefix,
        String suffix,
        String datePattern,
        Integer seqLength,
        String resetCycle,
        Integer stepSize,
        String status,
        Integer version,
        Instant createTime,
        Instant updateTime) {
}
