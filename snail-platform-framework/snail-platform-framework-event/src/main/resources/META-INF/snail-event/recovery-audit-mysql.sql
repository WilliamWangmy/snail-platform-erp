-- Snail Platform 事件模块：死信治理审计表（MySQL 8.4）。
-- 由持有 Outbox 的生产者模块通过自身迁移脚本执行；默认 JdbcEventRecoveryAuditSink 与状态迁移同事务写入。
CREATE TABLE event_recovery_audit (
    audit_id BIGINT NOT NULL AUTO_INCREMENT COMMENT '审计记录自增主键',
    actor_id BIGINT NOT NULL COMMENT '经授权确认的操作者 ID',
    actor_display_name VARCHAR(64) NOT NULL COMMENT '操作者显示名',
    producer_module VARCHAR(64) NOT NULL COMMENT '持有 Outbox 的生产者模块 ID',
    consumer_name VARCHAR(128) COLLATE utf8mb4_0900_as_cs NOT NULL COMMENT '订阅者名称，区分大小写',
    event_id CHAR(36) NOT NULL COMMENT '目标事件 ID',
    action VARCHAR(16) NOT NULL COMMENT '治理动作：REQUEUE/SKIP',
    reason VARCHAR(512) NOT NULL COMMENT '处置原因',
    occurred_at DATETIME(6) NOT NULL COMMENT '治理操作时刻，UTC',
    succeeded TINYINT(1) NOT NULL COMMENT '状态迁移是否实际生效',
    PRIMARY KEY (audit_id),
    KEY idx_event_recovery_audit_event (producer_module, consumer_name, event_id),
    KEY idx_event_recovery_audit_occurred (occurred_at),
    CONSTRAINT ck_event_recovery_audit_action CHECK (action IN ('REQUEUE', 'SKIP'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='死信治理审计日志';
