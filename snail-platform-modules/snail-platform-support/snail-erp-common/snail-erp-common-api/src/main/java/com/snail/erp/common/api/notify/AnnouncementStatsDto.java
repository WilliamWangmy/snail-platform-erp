package com.snail.erp.common.api.notify;

import java.math.BigDecimal;

/**
 * 公告已读统计；ALL 受众无用户总数来源，targetCount/readRate 返回 null。
 *
 * @param announcementId 公告 ID
 * @param readCount 已读记录数
 * @param targetCount 显式受众数（仅 USER 受众返回）
 * @param readRate 已读率（仅 USER 受众返回，targetCount 为 0 时为 0）
 */
public record AnnouncementStatsDto(Long announcementId, long readCount, Long targetCount, BigDecimal readRate) {
}
