package com.snail.platform.framework.event.retry;

/**
 * 死信治理审计出口，应用必须使用出站模块事务绑定的真实持久存储实现，
 * 写入失败时抛出异常以回滚状态迁移，不得吞掉异常。
 */
@FunctionalInterface
public interface EventRecoveryAuditSink {

    /**
     * 持久化一条治理审计记录。
     *
     * @param event 不含业务载荷的审计记录
     */
    void record(EventRecoveryAuditEvent event);
}
