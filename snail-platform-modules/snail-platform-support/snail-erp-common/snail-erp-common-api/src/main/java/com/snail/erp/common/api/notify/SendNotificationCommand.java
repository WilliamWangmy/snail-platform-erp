package com.snail.erp.common.api.notify;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 发送站内信命令；租户与操作者由上下文取得，调用方不得覆盖。
 *
 * @param templateCode 模板编码，必须命中当前租户已启用模板
 * @param channel 通道，P0 缺省且仅支持 IN_APP
 * @param recipientUserIds 收件用户 ID 列表，正整数、去重、1..上限
 * @param locale 请求语言，空时使用默认语言；实际按模板回退结果渲染
 * @param variables 模板变量，仅允许 schema 声明的简单类型值
 * @param linkUrl 可选站内跳转链接，仅允许站内相对路径或白名单 https 地址
 * @param priority 优先级 LOW/NORMAL/HIGH/URGENT，空时 NORMAL
 * @param bizType 可选业务类型（仅审计检索）
 * @param bizId 可选业务对象 ID（仅审计检索）
 * @param dedupeKey 可选业务幂等键，≤128；同一租户+通道+语言唯一
 * @param scheduledAt 可选计划发送时间，未来时间则消息为 SCHEDULED
 * @param expireAt 可选过期时间，必须晚于当前时间/计划发送时间
 */
public record SendNotificationCommand(
        String templateCode,
        String channel,
        List<Long> recipientUserIds,
        String locale,
        Map<String, Object> variables,
        String linkUrl,
        String priority,
        String bizType,
        String bizId,
        String dedupeKey,
        Instant scheduledAt,
        Instant expireAt) {
}
