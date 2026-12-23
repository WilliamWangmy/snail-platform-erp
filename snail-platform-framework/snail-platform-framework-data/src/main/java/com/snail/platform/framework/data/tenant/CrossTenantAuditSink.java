package com.snail.platform.framework.data.tenant;

/**
 * 受控跨租户执行审计落点 SPI，由接入审计存储或事件 Outbox 的业务/安全适配层提供。
 */
@FunctionalInterface
public interface CrossTenantAuditSink {

    /**
     * 记录一次执行结果；实现不得伪造成功事件，也不得把业务数据写入日志。
     *
     * @param event 跨租户执行审计事件
     */
    void record(CrossTenantAuditEvent event);
}
