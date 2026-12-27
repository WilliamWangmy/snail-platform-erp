package com.snail.platform.iam.api.dto.audit;

import java.time.Instant;

/**
 * 审计视图。
 *
 * @param id 审计 ID
 * @param tenantId 租户 ID（平台级为 NULL）
 * @param eventType 事件类型
 * @param principalType 主体类型
 * @param accountId 账号 ID
 * @param clientId 客户端标识
 * @param result 结果
 * @param detail 受控摘要 JSON
 * @param occurredAt 发生时刻
 */
public record AuditView(Long id, Long tenantId, String eventType, String principalType,
                        Long accountId, String clientId, String result, String detail, Instant occurredAt) {
}
