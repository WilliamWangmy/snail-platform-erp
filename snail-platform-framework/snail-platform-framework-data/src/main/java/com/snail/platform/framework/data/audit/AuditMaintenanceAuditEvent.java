package com.snail.platform.framework.data.audit;

import java.time.Instant;

/**
 * 一次受控审计维护操作的结果事件；不包含 SQL、原始业务数据或异常消息。
 *
 * @param moduleId 被维护的模块 id
 * @param operator 经可信审计主体提供者确认的操作者
 * @param occurredAt 本次维护使用的可信 UTC 时刻
 * @param purpose 经批准的维护用途
 * @param reason 申请该用途的原因
 * @param succeeded 是否成功完成
 * @param failureType 失败类型，即所抛异常的类全限定名；成功时为 null
 */
public record AuditMaintenanceAuditEvent(
        String moduleId,
        AuditActor operator,
        Instant occurredAt,
        String purpose,
        String reason,
        boolean succeeded,
        String failureType) {}
