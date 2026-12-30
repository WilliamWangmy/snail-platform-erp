-- 审批平台表（与 Flowable 引擎表同 schema，均由 Flyway 管理）

CREATE TABLE erp_approval_model (
    id BIGINT NOT NULL COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    model_key VARCHAR(128) NOT NULL COMMENT '流程模型键（租户内唯一）',
    name VARCHAR(256) NOT NULL COMMENT '名称',
    category VARCHAR(64) NULL COMMENT '分类',
    description VARCHAR(1024) NULL COMMENT '描述',
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT '状态',
    current_definition_id BIGINT NULL COMMENT '当前生效的流程定义 ID',
    draft_bpmn_xml LONGTEXT NULL COMMENT '草稿 BPMN XML',
    draft_form_schema_json LONGTEXT NULL COMMENT '草稿表单结构 JSON',
    form_schema_json LONGTEXT NULL COMMENT '表单结构 JSON',
    version_lock INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    created_by BIGINT NULL COMMENT '创建人 ID',
    created_at DATETIME(3) NOT NULL COMMENT '创建时间',
    updated_by BIGINT NULL COMMENT '更新人 ID',
    updated_at DATETIME(3) NOT NULL COMMENT '更新时间',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记（0 未删除，1 已删除）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_approval_model_key (tenant_id, model_key),
    KEY idx_approval_model_tenant_status (tenant_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批流程模型';

CREATE TABLE erp_approval_definition (
    id BIGINT NOT NULL COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    model_id BIGINT NOT NULL COMMENT '流程模型 ID',
    model_key VARCHAR(128) NOT NULL COMMENT '流程模型键（租户内唯一）',
    process_definition_id VARCHAR(128) NULL COMMENT 'Flowable 流程定义 ID',
    flowable_deployment_id VARCHAR(64) NULL COMMENT 'Flowable 部署 ID',
    version_no INT NOT NULL COMMENT '版本号',
    status VARCHAR(16) NOT NULL COMMENT '状态',
    bpmn_xml LONGTEXT NOT NULL COMMENT 'BPMN XML 内容',
    form_schema_json LONGTEXT NULL COMMENT '表单结构 JSON',
    xml_checksum VARCHAR(64) NOT NULL COMMENT 'BPMN XML 校验和',
    published_by BIGINT NULL COMMENT '发布人 ID',
    published_at DATETIME(3) NULL COMMENT '发布时间',
    created_at DATETIME(3) NOT NULL COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_approval_definition_version (tenant_id, model_id, version_no),
    KEY idx_approval_definition_model (tenant_id, model_id, version_no),
    KEY idx_approval_definition_process (process_definition_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批不可变发布版本';

CREATE TABLE erp_approval_template (
    id BIGINT NOT NULL COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    template_key VARCHAR(128) NOT NULL COMMENT '模板键（租户内唯一）',
    name VARCHAR(256) NOT NULL COMMENT '名称',
    category VARCHAR(64) NULL COMMENT '分类',
    description VARCHAR(1024) NULL COMMENT '描述',
    bpmn_xml LONGTEXT NOT NULL COMMENT 'BPMN XML 内容',
    form_schema_json LONGTEXT NULL COMMENT '表单结构 JSON',
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态',
    version_no INT NOT NULL DEFAULT 1 COMMENT '版本号',
    created_by BIGINT NULL COMMENT '创建人 ID',
    created_at DATETIME(3) NOT NULL COMMENT '创建时间',
    updated_by BIGINT NULL COMMENT '更新人 ID',
    updated_at DATETIME(3) NOT NULL COMMENT '更新时间',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记（0 未删除，1 已删除）',
    PRIMARY KEY (id),
    UNIQUE KEY uk_approval_template_key (tenant_id, template_key),
    KEY idx_approval_template_tenant (tenant_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批流程模板（tenant_id=0 为系统模板）';

CREATE TABLE erp_approval_instance (
    id BIGINT NOT NULL COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    business_type VARCHAR(128) NOT NULL COMMENT '业务类型',
    business_key VARCHAR(192) NOT NULL COMMENT '业务键',
    active_key VARCHAR(192) NULL COMMENT '运行中防重键（仅运行中实例有值）',
    business_title VARCHAR(512) NOT NULL COMMENT '业务标题',
    model_key VARCHAR(128) NOT NULL COMMENT '流程模型键（租户内唯一）',
    definition_id BIGINT NOT NULL COMMENT '流程定义 ID',
    definition_version INT NOT NULL COMMENT '流程定义版本号',
    process_instance_id VARCHAR(128) NULL COMMENT 'Flowable 流程实例 ID',
    start_user_id VARCHAR(64) NOT NULL COMMENT '发起人 ID',
    start_user_name VARCHAR(256) NULL COMMENT '发起人姓名',
    status VARCHAR(16) NOT NULL COMMENT '状态',
    status_reason VARCHAR(512) NULL COMMENT '状态原因说明',
    start_time DATETIME(3) NOT NULL COMMENT '开始时间',
    end_time DATETIME(3) NULL COMMENT '结束时间',
    finish_action VARCHAR(64) NULL COMMENT '结束动作',
    variables_snapshot_json LONGTEXT NULL COMMENT '变量快照 JSON',
    subject_snapshot_json LONGTEXT NULL COMMENT '发起主体快照 JSON',
    form_data_json LONGTEXT NULL COMMENT '表单数据 JSON',
    idempotency_key VARCHAR(128) NULL COMMENT '幂等键',
    created_at DATETIME(3) NOT NULL COMMENT '创建时间',
    updated_at DATETIME(3) NOT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_approval_instance_process (process_instance_id),
    UNIQUE KEY uk_approval_instance_active (tenant_id, business_type, active_key),
    UNIQUE KEY uk_approval_instance_idem (tenant_id, idempotency_key),
    KEY idx_approval_instance_status (tenant_id, status, start_time),
    KEY idx_approval_instance_starter (tenant_id, start_user_id, start_time),
    KEY idx_approval_instance_business (tenant_id, business_type, business_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批实例台账';

CREATE TABLE erp_approval_task_record (
    id BIGINT NOT NULL COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    instance_id BIGINT NOT NULL COMMENT '审批实例 ID',
    task_id VARCHAR(128) NULL COMMENT 'Flowable 任务 ID',
    task_def_key VARCHAR(128) NULL COMMENT '任务节点定义键',
    task_name VARCHAR(256) NULL COMMENT '任务节点名称',
    action VARCHAR(32) NOT NULL COMMENT '审批动作',
    operator_id VARCHAR(64) NULL COMMENT '操作人 ID',
    operator_name VARCHAR(256) NULL COMMENT '操作人姓名',
    target_user_id VARCHAR(64) NULL COMMENT '目标用户 ID',
    target_user_name VARCHAR(256) NULL COMMENT '目标用户姓名',
    comment VARCHAR(2048) NULL COMMENT '办理意见',
    variables_json LONGTEXT NULL COMMENT '本次动作变量 JSON',
    attachments_json LONGTEXT NULL COMMENT '附件信息 JSON',
    occurrence_time DATETIME(3) NOT NULL COMMENT '业务发生时间',
    created_at DATETIME(3) NOT NULL COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_approval_record_instance (tenant_id, instance_id, created_at),
    KEY idx_approval_record_operator (tenant_id, operator_id, created_at),
    KEY idx_approval_record_task (task_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批动作台账（只增不改）';

CREATE TABLE erp_approval_adhoc_sign (
    id BIGINT NOT NULL COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    instance_id BIGINT NOT NULL COMMENT '审批实例 ID',
    engine_task_id VARCHAR(128) NOT NULL COMMENT 'Flowable 引擎任务 ID',
    node_key VARCHAR(128) NULL COMMENT '流程节点键',
    sign_type VARCHAR(16) NOT NULL COMMENT '加签类型',
    signer_user_id VARCHAR(64) NOT NULL COMMENT '加签人 ID',
    signer_name VARCHAR(256) NULL COMMENT '加签人姓名',
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT '状态',
    original_operator_id VARCHAR(64) NULL COMMENT '原办理人 ID',
    held_variables_json LONGTEXT NULL COMMENT '暂存变量 JSON',
    comment VARCHAR(2048) NULL COMMENT '办理意见',
    created_by VARCHAR(64) NULL COMMENT '创建人 ID',
    created_at DATETIME(3) NOT NULL COMMENT '创建时间',
    finished_at DATETIME(3) NULL COMMENT '完成时间',
    PRIMARY KEY (id),
    KEY idx_approval_adhoc_task (tenant_id, engine_task_id, status),
    KEY idx_approval_adhoc_signer (tenant_id, signer_user_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='平台加签计划';

CREATE TABLE erp_approval_cc (
    id BIGINT NOT NULL COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    instance_id BIGINT NOT NULL COMMENT '审批实例 ID',
    user_id VARCHAR(64) NOT NULL COMMENT '用户 ID',
    user_name VARCHAR(256) NULL COMMENT '用户姓名',
    node_key VARCHAR(128) NULL COMMENT '流程节点键',
    read_at DATETIME(3) NULL COMMENT '阅读时间',
    created_at DATETIME(3) NOT NULL COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_approval_cc (tenant_id, instance_id, user_id, node_key),
    KEY idx_approval_cc_user (tenant_id, user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批抄送';

CREATE TABLE erp_approval_notification (
    id BIGINT NOT NULL COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    user_id VARCHAR(64) NOT NULL COMMENT '用户 ID',
    channel VARCHAR(16) NOT NULL COMMENT '通知渠道',
    type VARCHAR(64) NOT NULL COMMENT '通知类型',
    title VARCHAR(256) NOT NULL COMMENT '标题',
    content VARCHAR(4096) NULL COMMENT '内容',
    ref_type VARCHAR(64) NULL COMMENT '关联对象类型',
    ref_id VARCHAR(128) NULL COMMENT '关联对象 ID',
    read_at DATETIME(3) NULL COMMENT '阅读时间',
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT '状态',
    retry_count INT NOT NULL DEFAULT 0 COMMENT '重试次数',
    sent_at DATETIME(3) NULL COMMENT '发送时间',
    dedup_key VARCHAR(192) NULL COMMENT '去重键',
    created_at DATETIME(3) NOT NULL COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_approval_notification_dedup (tenant_id, dedup_key),
    KEY idx_approval_notification_user (tenant_id, user_id, read_at, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批通知与站内消息';

CREATE TABLE erp_approval_outbox_event (
    id BIGINT NOT NULL COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    event_id VARCHAR(64) NOT NULL COMMENT '事件 ID',
    event_type VARCHAR(96) NOT NULL COMMENT '事件类型',
    event_version INT NOT NULL DEFAULT 1 COMMENT '事件版本号',
    aggregate_type VARCHAR(64) NOT NULL COMMENT '聚合根类型',
    aggregate_id VARCHAR(128) NOT NULL COMMENT '聚合根 ID',
    payload_json LONGTEXT NOT NULL COMMENT '事件载荷 JSON',
    status VARCHAR(16) NOT NULL DEFAULT 'NEW' COMMENT '状态',
    retry_count INT NOT NULL DEFAULT 0 COMMENT '重试次数',
    next_retry_at DATETIME(3) NULL COMMENT '下次重试时间',
    lease_owner VARCHAR(128) NULL COMMENT '租约持有者',
    lease_until DATETIME(3) NULL COMMENT '租约到期时间',
    last_error VARCHAR(2048) NULL COMMENT '最近一次错误信息',
    created_at DATETIME(3) NOT NULL COMMENT '创建时间',
    sent_at DATETIME(3) NULL COMMENT '发送时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_approval_outbox_event (event_id),
    KEY idx_approval_outbox_scan (status, next_retry_at),
    KEY idx_approval_outbox_aggregate (tenant_id, aggregate_type, aggregate_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批事务发件箱';

CREATE TABLE erp_approval_idempotent_command (
    id BIGINT NOT NULL COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    idempotency_key VARCHAR(128) NOT NULL COMMENT '幂等键',
    command_type VARCHAR(64) NOT NULL COMMENT '命令类型',
    request_hash VARCHAR(64) NULL COMMENT '请求摘要哈希',
    result_ref VARCHAR(256) NULL COMMENT '执行结果引用',
    status VARCHAR(16) NOT NULL COMMENT '状态',
    expires_at DATETIME(3) NULL COMMENT '过期时间',
    created_at DATETIME(3) NOT NULL COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_approval_idem (tenant_id, idempotency_key),
    KEY idx_approval_idem_expire (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='关键命令幂等登记';

CREATE TABLE erp_approval_admin_log (
    id BIGINT NOT NULL COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    operator_id VARCHAR(64) NULL COMMENT '操作人 ID',
    action VARCHAR(96) NOT NULL COMMENT '审批动作',
    target_type VARCHAR(64) NOT NULL COMMENT '操作对象类型',
    target_id VARCHAR(128) NULL COMMENT '操作对象 ID',
    detail_json LONGTEXT NULL COMMENT '详情 JSON',
    reason VARCHAR(1024) NULL COMMENT '原因说明',
    created_at DATETIME(3) NOT NULL COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_approval_admin_log (tenant_id, created_at),
    KEY idx_approval_admin_log_target (tenant_id, target_type, target_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批管理动作审计';

CREATE TABLE erp_approval_migration_record (
    id BIGINT NOT NULL COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    instance_id BIGINT NOT NULL COMMENT '审批实例 ID',
    from_definition_id BIGINT NOT NULL COMMENT '迁移前流程定义 ID',
    to_definition_id BIGINT NOT NULL COMMENT '迁移后流程定义 ID',
    from_version INT NULL COMMENT '迁移前版本号',
    to_version INT NULL COMMENT '迁移后版本号',
    operator_id VARCHAR(64) NULL COMMENT '操作人 ID',
    reason VARCHAR(1024) NULL COMMENT '原因说明',
    status VARCHAR(16) NOT NULL COMMENT '状态',
    detail_json LONGTEXT NULL COMMENT '详情 JSON',
    created_at DATETIME(3) NOT NULL COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_approval_migration_instance (tenant_id, instance_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批实例迁移记录';

CREATE TABLE erp_approval_remote_service (
    id BIGINT NOT NULL COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    service_key VARCHAR(128) NOT NULL COMMENT '远程服务键（租户内唯一）',
    name VARCHAR(256) NOT NULL COMMENT '名称',
    base_url VARCHAR(512) NOT NULL COMMENT '服务基础地址',
    auth_type VARCHAR(32) NULL COMMENT '鉴权类型',
    secret_ref VARCHAR(256) NULL COMMENT '凭据引用（不保存明文）',
    timeout_ms INT NOT NULL DEFAULT 3000 COMMENT '调用超时时间（毫秒）',
    enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用（1 启用，0 禁用）',
    created_by BIGINT NULL COMMENT '创建人 ID',
    created_at DATETIME(3) NOT NULL COMMENT '创建时间',
    updated_by BIGINT NULL COMMENT '更新人 ID',
    updated_at DATETIME(3) NOT NULL COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_approval_remote_service (tenant_id, service_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批远程服务目录（白名单）';

CREATE TABLE erp_approval_tenant_config (
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    timezone VARCHAR(64) NOT NULL DEFAULT 'Asia/Shanghai' COMMENT '时区',
    notification_channels_json VARCHAR(1024) NULL COMMENT '通知渠道配置 JSON',
    reject_default TINYINT NOT NULL DEFAULT 1 COMMENT '驳回是否默认整单终止（1 是，0 否）',
    retention_days INT NOT NULL DEFAULT 365 COMMENT '数据保留天数',
    schema_mode VARCHAR(32) NOT NULL DEFAULT 'SHARED' COMMENT '数据库模式（如 SHARED）',
    updated_at DATETIME(3) NOT NULL COMMENT '更新时间',
    PRIMARY KEY (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='审批租户配置';
