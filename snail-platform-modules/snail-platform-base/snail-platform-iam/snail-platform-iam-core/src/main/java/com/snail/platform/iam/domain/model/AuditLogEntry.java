package com.snail.platform.iam.domain.model;

import java.time.Instant;

/**
 * 审计日志写入参数。
 *
 * @param tenantId 租户 ID，平台事件为空
 * @param eventType 事件类型
 * @param principalType 主体类型
 * @param accountId 账号 ID
 * @param subject 主体标识
 * @param clientId 客户端 ID
 * @param traceId 链路 ID
 * @param result 结果
 * @param detail 详情
 * @param occurredAt 发生时间
 * @param createdAt 创建时间
 */
public record AuditLogEntry(
        Long tenantId,
        String eventType,
        String principalType,
        Long accountId,
        String subject,
        String clientId,
        String traceId,
        String result,
        String detail,
        Instant occurredAt,
        Instant createdAt) {
}
