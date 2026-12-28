DROP TABLE IF EXISTS outbox_delivery;
DROP TABLE IF EXISTS outbox_event;
DROP TABLE IF EXISTS event_inbox;
DROP TABLE IF EXISTS event_recovery_audit;

CREATE TABLE outbox_event (
    event_id VARCHAR(36) PRIMARY KEY COMMENT '事件 ID，规范 UUID，主键；写入后不可修改',
    producer_module VARCHAR(64) NOT NULL COMMENT '所属启用模块 ID，用于绑定数据源与中继审计',
    event_type VARCHAR(160) NOT NULL COMMENT '事件类型全称（含主版本后缀）',
    event_version INT NOT NULL COMMENT '事件主版本号，必须大于 0 且与事件类型尾部一致',
    aggregate_id VARCHAR(128) NOT NULL COMMENT '聚合 ID，同一消费者内保序的第一排序键',
    scope VARCHAR(16) NOT NULL COMMENT '事件范围：GLOBAL/TENANT',
    tenant_id BIGINT COMMENT '租户 ID；TENANT 必填且为正整数，GLOBAL 为空',
    trace_id VARCHAR(64) COMMENT '追踪 ID，仅用于观测',
    locale VARCHAR(35) COMMENT '规范化语言标记，缺失可为空',
    occurred_at TIMESTAMP(6) NOT NULL COMMENT '业务发生时刻，UTC',
    payload CLOB NOT NULL COMMENT '冻结的业务载荷 JSON，写入前校验可序列化与大小上限',
    created_at TIMESTAMP(6) NOT NULL COMMENT '事件持久化时刻，UTC'
);

CREATE TABLE outbox_delivery (
    delivery_seq BIGINT NOT NULL AUTO_INCREMENT COMMENT '投递任务自增序号，用于同消费者同聚合保序',
    event_id VARCHAR(36) NOT NULL COMMENT '所属事件 ID，引用 outbox_event',
    consumer_name VARCHAR(128) NOT NULL COMMENT '订阅者名称，部署内唯一，区分大小写',
    aggregate_id VARCHAR(128) NOT NULL COMMENT '从事件复制的聚合 ID，用于保序查询',
    status VARCHAR(16) NOT NULL COMMENT '投递状态：PENDING/PROCESSING/RETRY_WAIT/COMPLETED/DEAD/SKIPPED',
    attempt_count INT NOT NULL COMMENT '已领取尝试次数，领取时递增',
    next_attempt_at TIMESTAMP(6) NOT NULL COMMENT '下一次可领取时刻，UTC',
    lease_owner VARCHAR(128) COMMENT '当前 PROCESSING 的实例与领取令牌；非 PROCESSING 为空',
    lease_until TIMESTAMP(6) COMMENT '当前租约到期时刻，UTC；过期后可被回收',
    last_error VARCHAR(1024) COMMENT '最近一次失败的受控摘要或异常类别，不得含载荷与敏感信息',
    created_at TIMESTAMP(6) NOT NULL COMMENT '投递任务创建时刻，UTC',
    updated_at TIMESTAMP(6) NOT NULL COMMENT '最近一次状态变更时刻，UTC',
    completed_at TIMESTAMP(6) COMMENT '变为 COMPLETED 或 SKIPPED 的时刻，UTC；用于清理',
    PRIMARY KEY (event_id, consumer_name),
    UNIQUE (delivery_seq)
);

CREATE TABLE event_inbox (
    consumer_name VARCHAR(128) NOT NULL COMMENT '订阅者名称，复合主键之一，区分大小写',
    event_id VARCHAR(36) NOT NULL COMMENT '已处理事件 ID，复合主键之一',
    processed_at TIMESTAMP(6) NOT NULL COMMENT '事件处理完成时刻，UTC',
    PRIMARY KEY (consumer_name, event_id)
);

CREATE TABLE event_recovery_audit (
    audit_id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '审计记录自增主键',
    actor_id BIGINT NOT NULL COMMENT '经授权确认的操作者 ID',
    actor_display_name VARCHAR(64) NOT NULL COMMENT '操作者显示名',
    producer_module VARCHAR(64) NOT NULL COMMENT '持有 Outbox 的生产者模块 ID',
    consumer_name VARCHAR(128) NOT NULL COMMENT '订阅者名称，区分大小写',
    event_id VARCHAR(36) NOT NULL COMMENT '目标事件 ID',
    action VARCHAR(16) NOT NULL COMMENT '治理动作：REQUEUE/SKIP',
    reason VARCHAR(512) NOT NULL COMMENT '处置原因',
    occurred_at TIMESTAMP(6) NOT NULL COMMENT '治理操作时刻，UTC',
    succeeded BOOLEAN NOT NULL COMMENT '状态迁移是否实际生效'
);
