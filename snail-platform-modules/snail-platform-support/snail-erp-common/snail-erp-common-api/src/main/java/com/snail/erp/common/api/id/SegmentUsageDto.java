package com.snail.erp.common.api.id;

import java.time.Instant;

/**
 * 某规则某周期的号段水位视图。
 *
 * @param cycleKey 周期键
 * @param allocatedMax 已分配最大序列
 * @param stepSize 最近号段步长
 * @param updatedAt 最后分配时间 UTC
 */
public record SegmentUsageDto(String cycleKey, Long allocatedMax, Integer stepSize, Instant updatedAt) {
}
