-- snail-platform-framework-event 消费模块 Inbox 表（MySQL 8.4，经模块 Flyway 迁移执行）
-- 与 framework-event META-INF/snail-event/inbox-mysql.sql 保持一致；IAM 作为 HRM 入职事件的消费方需要本表
CREATE TABLE event_inbox (
    consumer_name VARCHAR(128) COLLATE utf8mb4_0900_as_cs NOT NULL COMMENT '订阅者名称，复合主键之一，区分大小写',
    event_id CHAR(36) NOT NULL COMMENT '已处理事件 ID，复合主键之一',
    processed_at DATETIME(6) NOT NULL COMMENT '事件处理完成时刻，UTC',
    PRIMARY KEY (consumer_name, event_id),
    KEY idx_event_inbox_processed (processed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='事件消费幂等收件箱';
