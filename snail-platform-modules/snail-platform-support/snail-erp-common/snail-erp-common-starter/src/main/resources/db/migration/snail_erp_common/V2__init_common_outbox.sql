-- common 模块 Outbox/Inbox 表；与 framework-event 标准结构保持一致。

-- snail-platform-framework-event 生产模块 Outbox 表（MySQL 8.4，经模块 Flyway 迁移执行）
CREATE TABLE outbox_event (
    event_id CHAR(36) NOT NULL COMMENT '事件 ID，规范 UUID，主键；写入后不可修改',
    producer_module VARCHAR(64) NOT NULL COMMENT '所属启用模块 ID，用于绑定数据源与中继审计',
    event_type VARCHAR(160) NOT NULL COMMENT '事件类型全称（含主版本后缀）',
    event_version INT NOT NULL COMMENT '事件主版本号，必须大于 0 且与事件类型尾部一致',
    aggregate_id VARCHAR(128) NOT NULL COMMENT '聚合 ID，同一消费者内保序的第一排序键',
    scope VARCHAR(16) NOT NULL COMMENT '事件范围：GLOBAL/TENANT',
    tenant_id BIGINT NULL COMMENT '租户 ID；TENANT 必填且为正整数，GLOBAL 为空',
    trace_id VARCHAR(64) NULL COMMENT '追踪 ID，仅用于观测',
    locale VARCHAR(35) NULL COMMENT '规范化语言标记，缺失可为空',
    occurred_at DATETIME(6) NOT NULL COMMENT '业务发生时刻，UTC',
    payload JSON NOT NULL COMMENT '冻结的业务载荷 JSON，写入前校验可序列化与大小上限',
    created_at DATETIME(6) NOT NULL COMMENT '事件持久化时刻，UTC',
    PRIMARY KEY (event_id),
    KEY idx_outbox_event_created (created_at, event_id),
    CONSTRAINT ck_outbox_event_version CHECK (event_version > 0),
    CONSTRAINT ck_outbox_event_scope CHECK (scope IN ('GLOBAL', 'TENANT')),
    CONSTRAINT ck_outbox_event_tenant CHECK ((scope = 'TENANT' AND tenant_id > 0) OR (scope = 'GLOBAL' AND tenant_id IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Outbox 事件日志';

CREATE TABLE outbox_delivery (
    delivery_seq BIGINT NOT NULL AUTO_INCREMENT COMMENT '投递任务自增序号，用于同消费者同聚合保序',
    event_id CHAR(36) NOT NULL COMMENT '所属事件 ID，引用 outbox_event',
    consumer_name VARCHAR(128) COLLATE utf8mb4_0900_as_cs NOT NULL COMMENT '订阅者名称，部署内唯一，区分大小写',
    aggregate_id VARCHAR(128) NOT NULL COMMENT '从事件复制的聚合 ID，用于保序查询',
    status VARCHAR(16) NOT NULL COMMENT '投递状态：PENDING/PROCESSING/RETRY_WAIT/COMPLETED/DEAD/SKIPPED',
    attempt_count INT NOT NULL DEFAULT 0 COMMENT '已领取尝试次数，领取时递增',
    next_attempt_at DATETIME(6) NOT NULL COMMENT '下一次可领取时刻，UTC',
    lease_owner VARCHAR(128) NULL COMMENT '当前 PROCESSING 的实例与领取令牌；非 PROCESSING 为空',
    lease_until DATETIME(6) NULL COMMENT '当前租约到期时刻，UTC；过期后可被回收',
    last_error VARCHAR(1024) NULL COMMENT '最近一次失败的受控摘要或异常类别，不得含载荷与敏感信息',
    created_at DATETIME(6) NOT NULL COMMENT '投递任务创建时刻，UTC',
    updated_at DATETIME(6) NOT NULL COMMENT '最近一次状态变更时刻，UTC',
    completed_at DATETIME(6) NULL COMMENT '变为 COMPLETED 或 SKIPPED 的时刻，UTC；用于清理',
    PRIMARY KEY (event_id, consumer_name),
    UNIQUE KEY uk_outbox_delivery_seq (delivery_seq),
    KEY idx_outbox_delivery_due (status, next_attempt_at),
    KEY idx_outbox_delivery_order (consumer_name, aggregate_id, delivery_seq),
    KEY idx_outbox_delivery_lease (lease_until),
    KEY idx_outbox_delivery_completed (completed_at),
    CONSTRAINT fk_outbox_delivery_event FOREIGN KEY (event_id) REFERENCES outbox_event (event_id),
    CONSTRAINT ck_outbox_delivery_status CHECK (status IN ('PENDING', 'PROCESSING', 'RETRY_WAIT', 'COMPLETED', 'DEAD', 'SKIPPED')),
    CONSTRAINT ck_outbox_delivery_attempt CHECK (attempt_count >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='Outbox 本地订阅者投递任务';

-- 消费模块 Inbox 表（公告/站内信事件幂等消费预留）
-- snail-platform-framework-event 消费模块 Inbox 表（MySQL 8.4，经模块 Flyway 迁移执行）
CREATE TABLE event_inbox (
    consumer_name VARCHAR(128) COLLATE utf8mb4_0900_as_cs NOT NULL COMMENT '订阅者名称，复合主键之一，区分大小写',
    event_id CHAR(36) NOT NULL COMMENT '已处理事件 ID，复合主键之一',
    processed_at DATETIME(6) NOT NULL COMMENT '事件处理完成时刻，UTC',
    PRIMARY KEY (consumer_name, event_id),
    KEY idx_event_inbox_processed (processed_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='事件消费幂等收件箱';
