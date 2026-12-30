package com.snail.erp.common.api.notify;

import java.time.Instant;

/**
 * 通知模板头视图。
 *
 * @param id 模板主键
 * @param templateCode 模板编码
 * @param channel 通道
 * @param category 通知分类
 * @param name 展示名
 * @param status DRAFT/DISABLED/ENABLED
 * @param activeVersion 当前启用版本号，无发布版本为空
 * @param version 乐观锁版本号
 * @param createTime 创建时间 UTC
 * @param updateTime 更新时间 UTC
 */
public record NotifyTemplateDto(
        Long id,
        String templateCode,
        String channel,
        String category,
        String name,
        String status,
        Integer activeVersion,
        Integer version,
        Instant createTime,
        Instant updateTime) {
}
