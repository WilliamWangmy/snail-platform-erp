package com.snail.platform.framework.data.tenant;

import com.snail.platform.framework.data.audit.AuditActor;
import java.time.Instant;

/**
 * 一次受控跨租户执行的结果审计事件；不包含 SQL、业务数据或异常原文。
 *
 * @param actor 操作者
 * @param targetTenantId 目标租户 ID
 * @param purpose 经批准的操作用途
 * @param reason 申请该用途的原因
 * @param occurredAt 统一时钟记录的完成时刻
 * @param succeeded 是否成功完成
 * @param failureType 失败类型；成功时为 null，不含异常消息
 */
public record CrossTenantAuditEvent(
        AuditActor actor,
        long targetTenantId,
        String purpose,
        String reason,
        Instant occurredAt,
        boolean succeeded,
        String failureType) {}
