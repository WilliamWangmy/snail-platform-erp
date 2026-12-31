package com.snail.platform.iam.domain.model;

import java.time.Instant;

/**
 * 审计日志分页查询条件。
 *
 * @param eventType 事件类型
 * @param accountId 账号 ID
 * @param from 起始时间
 * @param to 结束时间
 * @param subjectKeyword 主体关键字
 * @param tenantId 租户 ID，平台范围查询时为空
 * @param platformScope 是否平台级查询（tenant_id IS NULL）
 * @param page 页码（从 1 开始）
 * @param size 每页大小
 */
public record AuditLogQuery(
        String eventType,
        Long accountId,
        Instant from,
        Instant to,
        String subjectKeyword,
        Long tenantId,
        boolean platformScope,
        int page,
        int size) {
}
