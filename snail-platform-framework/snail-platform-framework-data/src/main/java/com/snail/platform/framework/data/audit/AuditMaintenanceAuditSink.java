package com.snail.platform.framework.data.audit;

/**
 * 受控审计维护的结果审计落点 SPI，由接入审计存储或事件 Outbox 的适配层提供。
 */
@FunctionalInterface
public interface AuditMaintenanceAuditSink {

    /**
     * 记录一次维护操作结果。
     *
     * @param event 维护审计事件
     */
    void record(AuditMaintenanceAuditEvent event);
}
