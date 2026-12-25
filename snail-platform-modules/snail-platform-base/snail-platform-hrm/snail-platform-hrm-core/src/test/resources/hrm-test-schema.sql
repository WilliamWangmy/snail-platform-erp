-- HRM H2 集成测试 Schema（MySQL 兼容模式；保留唯一键、关键列类型与字段备注，不复制 MySQL 外键）
CREATE TABLE IF NOT EXISTS hrm_organization (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    parent_id BIGINT NULL COMMENT '上级组织 ID；根节点为空',
    org_type VARCHAR(32) NOT NULL COMMENT '组织类型：GROUP/LEGAL_ENTITY/COMPANY/FACTORY/DEPARTMENT',
    code VARCHAR(64) NOT NULL COMMENT '组织编码，租户内唯一，创建后不可变',
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '同级排序号，越小越靠前',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time TIMESTAMP(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time TIMESTAMP(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0=未删除，1=已删除；HRM 业务不删除',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    CONSTRAINT uk_h2_org_code UNIQUE (tenant_id, code)
);

CREATE TABLE IF NOT EXISTS hrm_position (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    org_id BIGINT NOT NULL COMMENT '岗位归属组织 ID，创建后不可变',
    code VARCHAR(64) NOT NULL COMMENT '岗位编码，租户内唯一，创建后不可变',
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '组织内排序号',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time TIMESTAMP(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time TIMESTAMP(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    CONSTRAINT uk_h2_position_code UNIQUE (tenant_id, code)
);

CREATE TABLE IF NOT EXISTS hrm_employee (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    employee_no VARCHAR(64) NOT NULL COMMENT '工号，租户内唯一，创建后不可变，再次入职复用',
    name VARCHAR(128) NOT NULL COMMENT '规范姓名',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time TIMESTAMP(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time TIMESTAMP(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    CONSTRAINT uk_h2_employee_no UNIQUE (tenant_id, employee_no)
);

CREATE TABLE IF NOT EXISTS hrm_employee_profile (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    employee_id BIGINT NOT NULL COMMENT '员工 ID，与员工一对一',
    gender_code VARCHAR(16) NULL COMMENT '性别编码',
    birth_date DATE NULL COMMENT '出生日期',
    mobile VARCHAR(32) NULL COMMENT '手机号',
    email VARCHAR(254) NULL COMMENT '电子邮箱',
    id_type VARCHAR(32) NULL COMMENT '证件类型编码',
    id_no_cipher VARBINARY(512) NULL COMMENT '证件号密文信封，含密钥版本与随机 IV',
    id_no_hash VARCHAR(64) NULL COMMENT '证件号 HMAC-SHA256 十六进制摘要',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time TIMESTAMP(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time TIMESTAMP(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    CONSTRAINT uk_h2_profile_employee UNIQUE (tenant_id, employee_id)
);

CREATE TABLE IF NOT EXISTS hrm_employment (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    employee_id BIGINT NOT NULL COMMENT '员工 ID',
    legal_entity_id BIGINT NOT NULL COMMENT '雇佣法人组织 ID，必须为 LEGAL_ENTITY',
    employment_type VARCHAR(32) NOT NULL COMMENT '雇佣类型',
    employment_status VARCHAR(16) NOT NULL COMMENT '雇佣状态',
    probation_end_date DATE NULL COMMENT '计划试用期结束日期',
    start_date DATE NOT NULL COMMENT '开始日期，含当日',
    end_date DATE NULL COMMENT '结束日期，不含当日；空表示未结束',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time TIMESTAMP(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time TIMESTAMP(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号'
);

CREATE TABLE IF NOT EXISTS hrm_employee_assignment (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    employee_id BIGINT NOT NULL COMMENT '员工 ID',
    employment_id BIGINT NOT NULL COMMENT '雇佣关系 ID',
    org_id BIGINT NOT NULL COMMENT '任职组织 ID',
    position_id BIGINT NOT NULL COMMENT '岗位 ID，岗位归属组织必须等于 org_id',
    is_primary TINYINT NOT NULL DEFAULT 1 COMMENT '是否主任职：1=是，0=否',
    report_to_assignment_id BIGINT NULL COMMENT '直接汇报经理任职 ID',
    valid_from DATE NOT NULL COMMENT '任职生效日期，含当日',
    valid_to DATE NULL COMMENT '任职终止日期，不含当日；空表示未关闭',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time TIMESTAMP(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time TIMESTAMP(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号'
);

CREATE TABLE IF NOT EXISTS hrm_employee_change (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    employee_id BIGINT NOT NULL COMMENT '员工 ID',
    change_type VARCHAR(32) NOT NULL COMMENT '异动类型：ONBOARD/REGULARIZE/TRANSFER/OFFBOARD',
    effective_date DATE NOT NULL COMMENT '异动生效日期；离职时为雇佣结束日（不含当日）',
    request_id VARCHAR(64) NOT NULL COMMENT '接口幂等键，租户内唯一',
    from_employment_id BIGINT NULL COMMENT '异动前雇佣关系 ID；入职为空',
    to_employment_id BIGINT NULL COMMENT '异动后雇佣关系 ID；离职指向同一雇佣行',
    from_primary_assignment_id BIGINT NULL COMMENT '异动前主任职 ID；入职为空',
    to_primary_assignment_id BIGINT NULL COMMENT '异动后主任职 ID；离职为空',
    from_status VARCHAR(16) NULL COMMENT '异动前雇佣状态',
    to_status VARCHAR(16) NULL COMMENT '异动后雇佣状态',
    reason_code VARCHAR(64) NULL COMMENT '异动原因编码',
    remark VARCHAR(500) NULL COMMENT '操作人原始备注',
    creator_id BIGINT NOT NULL COMMENT '操作人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '操作人姓名快照',
    create_time TIMESTAMP(3) NOT NULL COMMENT '异动记录创建时间，UTC',
    CONSTRAINT uk_h2_change_request UNIQUE (tenant_id, request_id)
);

CREATE TABLE IF NOT EXISTS hrm_i18n_name (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    resource_type VARCHAR(32) NOT NULL COMMENT '资源类型：ORGANIZATION/POSITION',
    resource_id BIGINT NOT NULL COMMENT '组织或岗位主键 ID；多态引用',
    locale VARCHAR(35) NOT NULL COMMENT '规范化 BCP 47 语言标签',
    name VARCHAR(255) NOT NULL COMMENT '该语言下的资源名称',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time TIMESTAMP(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time TIMESTAMP(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    CONSTRAINT uk_h2_i18n_resource UNIQUE (tenant_id, resource_type, resource_id, locale)
);

CREATE TABLE IF NOT EXISTS outbox_event (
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

CREATE TABLE IF NOT EXISTS outbox_delivery (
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

CREATE TABLE IF NOT EXISTS event_inbox (
    consumer_name VARCHAR(128) NOT NULL COMMENT '订阅者名称，复合主键之一，区分大小写',
    event_id VARCHAR(36) NOT NULL COMMENT '已处理事件 ID，复合主键之一',
    processed_at TIMESTAMP(6) NOT NULL COMMENT '事件处理完成时刻，UTC',
    PRIMARY KEY (consumer_name, event_id)
);
