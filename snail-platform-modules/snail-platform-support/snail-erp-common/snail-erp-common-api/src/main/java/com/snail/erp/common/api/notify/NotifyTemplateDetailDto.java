package com.snail.erp.common.api.notify;

import java.time.Instant;
import java.util.List;

/**
 * 通知模板详情，含版本摘要列表。
 *
 * @param id 模板主键
 * @param templateCode 模板编码
 * @param channel 通道
 * @param category 通知分类
 * @param name 展示名
 * @param status 模板状态
 * @param activeVersion 当前启用版本号
 * @param version 乐观锁版本号
 * @param createTime 创建时间 UTC
 * @param updateTime 更新时间 UTC
 * @param versions 版本摘要，按版本号倒序
 */
public record NotifyTemplateDetailDto(
        Long id,
        String templateCode,
        String channel,
        String category,
        String name,
        String status,
        Integer activeVersion,
        Integer version,
        Instant createTime,
        Instant updateTime,
        List<TemplateVersionSummaryDto> versions) {
}
