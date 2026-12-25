-- snail-platform-framework-event 消费模块 Inbox 表（MySQL 8.4，经模块 Flyway 迁移执行）
CREATE TABLE event_inbox (
    consumer_name VARCHAR(128) COLLATE utf8mb4_0900_as_cs NOT NULL,
    event_id CHAR(36) NOT NULL,
    processed_at DATETIME(6) NOT NULL,
    PRIMARY KEY (consumer_name, event_id),
    KEY idx_event_inbox_processed (processed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
