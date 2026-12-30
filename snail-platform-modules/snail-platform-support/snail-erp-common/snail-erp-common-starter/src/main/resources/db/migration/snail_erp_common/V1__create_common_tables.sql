-- snail-erp-common P0 业务表（MySQL 8.4 / InnoDB）
-- Schema: snail_erp_common
-- 约定：时间 DATETIME(3) UTC；所有业务表带 tenant_id；同 Schema 复合外键带 tenant_id
-- 跨服务实体（user_id/biz_id）只做逻辑引用，不建跨 Schema 外键
-- ============================================================

-- 1. 编号规则
CREATE TABLE common_id_rule (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    rule_code VARCHAR(64) NOT NULL COMMENT '规则编码，租户内唯一，创建后不可变',
    name VARCHAR(128) NOT NULL COMMENT '规则展示名称',
    biz_type VARCHAR(64) NOT NULL COMMENT '业务类型稳定编码，仅分类/展示，不参与自动路由',
    prefix VARCHAR(32) NOT NULL DEFAULT '' COMMENT '编号前缀，字符集 [A-Za-z0-9_-]，创建后不可变',
    suffix VARCHAR(32) NOT NULL DEFAULT '' COMMENT '编号后缀，字符集 [A-Za-z0-9_-]，创建后不可变',
    date_pattern VARCHAR(32) NOT NULL DEFAULT '' COMMENT '日期段模板，白名单 yyyy/yy/MM/dd 与 -/_，创建后不可变',
    seq_length INT NOT NULL COMMENT '流水位数 1-20，创建后不可变',
    reset_cycle VARCHAR(16) NOT NULL DEFAULT 'NONE' COMMENT '重置周期：NONE/DAY/MONTH/YEAR，创建后不可变',
    step_size INT NOT NULL DEFAULT 100 COMMENT '号段步长 1-10000，修改只影响后续号段',
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID，系统任务为 0',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID，系统任务为 0',
    updater_name VARCHAR(64) NOT NULL COMMENT '最后更新人姓名快照',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_id_rule_code (tenant_id, rule_code),
    UNIQUE KEY uk_common_id_rule_tenant (tenant_id, id),
    KEY idx_common_id_rule_status (tenant_id, status),
    CONSTRAINT chk_common_id_rule_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_common_id_rule_reset CHECK (reset_cycle IN ('NONE', 'DAY', 'MONTH', 'YEAR')),
    CONSTRAINT chk_common_id_rule_seq CHECK (seq_length BETWEEN 1 AND 20),
    CONSTRAINT chk_common_id_rule_step CHECK (step_size BETWEEN 1 AND 10000),
    CONSTRAINT chk_common_id_rule_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 编号规则';

-- 2. 编号号段水位
CREATE TABLE common_id_segment (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    rule_id BIGINT NOT NULL COMMENT '编号规则 ID',
    cycle_key VARCHAR(16) NOT NULL DEFAULT '' COMMENT '周期键：NONE 为空；DAY=yyyyMMdd；MONTH=yyyyMM；YEAR=yyyy',
    allocated_max BIGINT NOT NULL COMMENT '该规则该周期已分配到的最大序列值（号段上界）',
    step_size INT NOT NULL COMMENT '本次/最近一次号段步长（审计用）',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    update_time DATETIME(3) NOT NULL COMMENT '最后分配时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_id_segment_cycle (tenant_id, rule_id, cycle_key),
    CONSTRAINT fk_common_id_segment_rule FOREIGN KEY (tenant_id, rule_id)
        REFERENCES common_id_rule (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_common_id_segment_max CHECK (allocated_max >= 0),
    CONSTRAINT chk_common_id_segment_step CHECK (step_size BETWEEN 1 AND 10000),
    CONSTRAINT chk_common_id_segment_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 编号号段分配水位';

-- 3. 文件对象元数据
CREATE TABLE common_file_object (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID/对象 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    storage_provider VARCHAR(32) NOT NULL DEFAULT 'S3' COMMENT '存储适配类型，P0 仅 S3',
    storage_bucket VARCHAR(128) NOT NULL COMMENT '对象所在桶',
    object_key VARCHAR(512) NOT NULL COMMENT '对象 Key，服务端随机生成，不信任客户端',
    original_name VARCHAR(255) NOT NULL COMMENT '原始文件名（展示用，需前端转义）',
    extension VARCHAR(32) NOT NULL DEFAULT '' COMMENT '规范化小写扩展名（不含点）',
    content_type VARCHAR(128) NOT NULL COMMENT '声明的 Media Type，完成确认后更新为校验后的类型',
    size_bytes BIGINT NOT NULL DEFAULT 0 COMMENT '声明/实际大小（字节）',
    sha256 CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '可选客户端声明 SHA-256，P0 不作为安全/去重依据',
    status VARCHAR(16) NOT NULL DEFAULT 'INIT' COMMENT '状态：INIT/AVAILABLE/REJECTED/DELETED',
    uploader_id BIGINT NOT NULL COMMENT '上传人 ID（逻辑引用 IAM，不建外键）',
    expire_at DATETIME(3) NULL COMMENT 'INIT 清理截止时间；AVAILABLE 为 NULL',
    available_at DATETIME(3) NULL COMMENT '完成确认时间 UTC',
    deleted_at DATETIME(3) NULL COMMENT '软删除时间 UTC',
    delete_reason VARCHAR(32) NULL COMMENT '删除原因：UPLOAD_EXPIRED/UNBOUND_EXPIRED/USER_DELETE/ADMIN_DELETE/VERIFY_FAILED',
    object_deleted_at DATETIME(3) NULL COMMENT '存储对象物理删除成功时间 UTC',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_file_object_key (tenant_id, object_key),
    UNIQUE KEY uk_common_file_tenant (tenant_id, id),
    KEY idx_common_file_cleanup (tenant_id, status, expire_at),
    KEY idx_common_file_soft_deleted (tenant_id, status, deleted_at),
    KEY idx_common_file_uploader (tenant_id, uploader_id, create_time),
    CONSTRAINT chk_common_file_status CHECK (status IN ('INIT', 'AVAILABLE', 'REJECTED', 'DELETED')),
    CONSTRAINT chk_common_file_size CHECK (size_bytes >= 0),
    CONSTRAINT chk_common_file_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 文件对象元数据';

-- 4. 文件业务绑定
CREATE TABLE common_file_binding (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    file_id BIGINT NOT NULL COMMENT '文件对象 ID',
    biz_type VARCHAR(64) NOT NULL COMMENT '业务类型稳定编码，如 SALES_ORDER/ANNOUNCEMENT',
    biz_id VARCHAR(64) NOT NULL COMMENT '业务对象 ID 字符串（逻辑引用，不建外键）',
    usage_type VARCHAR(32) NOT NULL DEFAULT 'ATTACHMENT' COMMENT '用途：ATTACHMENT/IMAGE/PRINT/ANNOUNCEMENT 等',
    created_by BIGINT NOT NULL COMMENT '绑定操作人 ID，系统任务为 0',
    create_time DATETIME(3) NOT NULL COMMENT '绑定时间 UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_file_binding_unique (tenant_id, file_id, biz_type, biz_id, usage_type),
    KEY idx_common_file_binding_biz (tenant_id, biz_type, biz_id, create_time),
    KEY idx_common_file_binding_file (tenant_id, file_id),
    CONSTRAINT fk_common_file_binding_file FOREIGN KEY (tenant_id, file_id)
        REFERENCES common_file_object (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 文件与业务对象绑定';

-- 5. 通知模板头
CREATE TABLE common_notify_template (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    template_code VARCHAR(64) NOT NULL COMMENT '模板编码，租户内按通道唯一，创建后不可变',
    channel VARCHAR(16) NOT NULL DEFAULT 'IN_APP' COMMENT '通道：P0 仅 IN_APP',
    category VARCHAR(32) NOT NULL DEFAULT 'BUSINESS' COMMENT '通知分类：SYSTEM/SECURITY/BUSINESS/APPROVAL 等稳定编码',
    name VARCHAR(128) NOT NULL COMMENT '模板展示名',
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT '状态：DRAFT/DISABLED/ENABLED',
    active_version INT NULL COMMENT '当前启用版本号；无发布版本为 NULL',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    updater_name VARCHAR(64) NOT NULL COMMENT '最后更新人姓名快照',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_template_code (tenant_id, template_code, channel),
    UNIQUE KEY uk_common_notify_template_tenant (tenant_id, id),
    KEY idx_common_notify_template_status (tenant_id, status, channel),
    CONSTRAINT chk_common_notify_template_status CHECK (status IN ('DRAFT', 'DISABLED', 'ENABLED')),
    CONSTRAINT chk_common_notify_template_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 通知模板头';

-- 6. 通知模板版本
CREATE TABLE common_notify_template_version (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    template_id BIGINT NOT NULL COMMENT '模板头 ID',
    version_no INT NOT NULL COMMENT '版本号，从 1 递增',
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT '状态：DRAFT/PUBLISHED/RETIRED',
    variable_schema JSON NULL COMMENT '变量 schema（JSON），声明允许的变量名/类型/必填/最大长度',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    updater_name VARCHAR(64) NOT NULL COMMENT '最后更新人姓名快照',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    published_by_id BIGINT NULL COMMENT '发布人 ID',
    published_by_name VARCHAR(64) NULL COMMENT '发布人姓名快照',
    published_at DATETIME(3) NULL COMMENT '发布时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_template_version (tenant_id, template_id, version_no),
    UNIQUE KEY uk_common_notify_template_version_tenant (tenant_id, id),
    KEY idx_common_notify_template_version_status (tenant_id, template_id, status),
    CONSTRAINT fk_common_notify_template_version_template FOREIGN KEY (tenant_id, template_id)
        REFERENCES common_notify_template (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_common_notify_template_version_no CHECK (version_no >= 1),
    CONSTRAINT chk_common_notify_template_version_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'RETIRED')),
    CONSTRAINT chk_common_notify_template_version_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 通知模板版本';

-- 7. 通知模板版本多语言内容
CREATE TABLE common_notify_template_i18n (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    version_id BIGINT NOT NULL COMMENT '模板版本 ID',
    locale VARCHAR(16) NOT NULL COMMENT 'BCP 47 语言标签，如 zh-CN/en-US',
    subject VARCHAR(200) NOT NULL COMMENT '标题模板（纯文本，支持变量，发送时渲染）',
    content MEDIUMTEXT NOT NULL COMMENT '正文模板（纯文本，支持变量，FreeMarker 严格模式渲染）',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_template_i18n (tenant_id, version_id, locale),
    CONSTRAINT fk_common_notify_template_i18n_version FOREIGN KEY (tenant_id, version_id)
        REFERENCES common_notify_template_version (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 通知模板多语言内容';

-- 8. 通知通道配置
CREATE TABLE common_notify_channel_config (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    channel VARCHAR(16) NOT NULL COMMENT '通道编码：IN_APP/EMAIL/SMS/WECOM 等',
    enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否启用：0/1；无记录默认 IN_APP 启用',
    config_json JSON NULL COMMENT '非敏感配置；禁止保存密钥/令牌/密码',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_channel_config (tenant_id, channel),
    CONSTRAINT chk_common_notify_channel_enabled CHECK (enabled IN (0, 1)),
    CONSTRAINT chk_common_notify_channel_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 通知通道配置';

-- 9. 通知消息快照
CREATE TABLE common_notify_message (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    template_code VARCHAR(64) NOT NULL COMMENT '模板编码快照',
    template_version INT NULL COMMENT '模板版本号快照',
    channel VARCHAR(16) NOT NULL DEFAULT 'IN_APP' COMMENT '通道，P0 仅 IN_APP',
    category VARCHAR(32) NOT NULL COMMENT '通知分类快照，用于偏好/筛选',
    locale VARCHAR(16) NOT NULL COMMENT '渲染语言',
    subject VARCHAR(200) NOT NULL COMMENT '渲染后的标题快照',
    content MEDIUMTEXT NOT NULL COMMENT '渲染后的正文快照（纯文本）',
    link_url VARCHAR(512) NULL COMMENT '站内跳转链接，经允许列表校验',
    priority VARCHAR(16) NOT NULL DEFAULT 'NORMAL' COMMENT '优先级：LOW/NORMAL/HIGH/URGENT',
    biz_type VARCHAR(64) NULL COMMENT '业务类型（逻辑引用）',
    biz_id VARCHAR(64) NULL COMMENT '业务对象 ID（逻辑引用）',
    dedupe_key VARCHAR(128) NULL COMMENT '发送幂等键（同一租户+通道+语言唯一）',
    scheduled_at DATETIME(3) NULL COMMENT '计划发送时间 UTC；空/过去表示立即',
    expire_at DATETIME(3) NULL COMMENT '消息过期时间 UTC；空表示不过期',
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT '状态：SCHEDULED/PENDING/SENT/PARTIAL/FAILED/CANCELLED',
    creator_id BIGINT NOT NULL COMMENT '发起人 ID，系统任务为 0',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_message_tenant (tenant_id, id),
    UNIQUE KEY uk_common_notify_message_dedupe (tenant_id, channel, dedupe_key, locale),
    KEY idx_common_notify_message_due (tenant_id, status, scheduled_at),
    KEY idx_common_notify_message_biz (tenant_id, biz_type, biz_id),
    CONSTRAINT chk_common_notify_message_status CHECK (status IN ('SCHEDULED', 'PENDING', 'SENT', 'PARTIAL', 'FAILED', 'CANCELLED')),
    CONSTRAINT chk_common_notify_message_priority CHECK (priority IN ('LOW', 'NORMAL', 'HIGH', 'URGENT')),
    CONSTRAINT chk_common_notify_message_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 通知消息快照';

-- 10. 用户站内信收件箱
CREATE TABLE common_notify_inbox (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    message_id BIGINT NOT NULL COMMENT '通知消息 ID',
    recipient_user_id BIGINT NOT NULL COMMENT '收件用户 ID（逻辑引用 IAM，不建外键）',
    read_at DATETIME(3) NULL COMMENT '首次已读时间 UTC',
    archived_at DATETIME(3) NULL COMMENT '归档时间 UTC；归档后默认列表不展示',
    deleted_at DATETIME(3) NULL COMMENT '用户移除时间 UTC；软删除',
    create_time DATETIME(3) NOT NULL COMMENT '入箱时间 UTC',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_inbox_message_user (tenant_id, message_id, recipient_user_id),
    KEY idx_common_notify_inbox_user (tenant_id, recipient_user_id, deleted_at, archived_at, create_time),
    KEY idx_common_notify_inbox_unread (tenant_id, recipient_user_id, deleted_at, read_at),
    CONSTRAINT fk_common_notify_inbox_message FOREIGN KEY (tenant_id, message_id)
        REFERENCES common_notify_message (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 用户站内信收件箱';

-- 11. 通知投递记录
CREATE TABLE common_notify_delivery (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    message_id BIGINT NOT NULL COMMENT '通知消息 ID',
    recipient_user_id BIGINT NOT NULL COMMENT '收件用户 ID（逻辑引用）',
    channel VARCHAR(16) NOT NULL COMMENT '投递通道',
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING/SENDING/SENT/RETRY_WAIT/FAILED/DEAD/CANCELLED',
    attempt_count INT NOT NULL DEFAULT 0 COMMENT '已尝试次数',
    next_retry_at DATETIME(3) NULL COMMENT '下次重试时间 UTC',
    last_error VARCHAR(512) NULL COMMENT '最近一次失败摘要（脱敏、截断，不含正文/凭据）',
    sent_at DATETIME(3) NULL COMMENT '成功送达时间 UTC',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_delivery_unique (tenant_id, message_id, recipient_user_id, channel),
    KEY idx_common_notify_delivery_due (tenant_id, status, next_retry_at),
    KEY idx_common_notify_delivery_message (tenant_id, message_id, status),
    CONSTRAINT fk_common_notify_delivery_message FOREIGN KEY (tenant_id, message_id)
        REFERENCES common_notify_message (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_common_notify_delivery_status CHECK (status IN ('PENDING', 'SENDING', 'SENT', 'RETRY_WAIT', 'FAILED', 'DEAD', 'CANCELLED')),
    CONSTRAINT chk_common_notify_delivery_attempt CHECK (attempt_count >= 0),
    CONSTRAINT chk_common_notify_delivery_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 通知投递记录';

-- 12. 用户通知偏好
CREATE TABLE common_notify_preference (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    user_id BIGINT NOT NULL COMMENT '用户 ID（逻辑引用 IAM，不建外键）',
    category VARCHAR(32) NOT NULL COMMENT '通知分类稳定编码',
    in_app_enabled TINYINT NOT NULL DEFAULT 1 COMMENT '是否接收站内信：0/1；无记录默认 1',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_preference_user (tenant_id, user_id, category),
    CONSTRAINT chk_common_notify_preference_enabled CHECK (in_app_enabled IN (0, 1)),
    CONSTRAINT chk_common_notify_preference_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 用户通知分类偏好';

-- 13. 公告主档
CREATE TABLE common_notify_announcement (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    announcement_code VARCHAR(64) NOT NULL COMMENT '公告编码，租户内唯一，创建后不可变',
    category VARCHAR(32) NOT NULL DEFAULT 'NOTICE' COMMENT '公告分类稳定编码',
    priority VARCHAR(16) NOT NULL DEFAULT 'NORMAL' COMMENT '优先级：LOW/NORMAL/HIGH/URGENT',
    pinned TINYINT NOT NULL DEFAULT 0 COMMENT '是否置顶：0/1',
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT' COMMENT '状态：DRAFT/SCHEDULED/PUBLISHED/WITHDRAWN/EXPIRED',
    audience_type VARCHAR(16) NOT NULL DEFAULT 'ALL' COMMENT '受众类型：ALL=全租户，USER=显式用户列表',
    publish_at DATETIME(3) NULL COMMENT '计划/实际生效时间 UTC；SCHEDULED/PUBLISHED 时必填',
    expire_at DATETIME(3) NULL COMMENT '过期时间 UTC；空表示不过期',
    published_at DATETIME(3) NULL COMMENT '实际发布时刻 UTC',
    withdrawn_at DATETIME(3) NULL COMMENT '撤回时间 UTC',
    publisher_id BIGINT NULL COMMENT '发布人 ID',
    publisher_name VARCHAR(64) NULL COMMENT '发布人姓名快照',
    withdrawer_id BIGINT NULL COMMENT '撤回人 ID',
    withdrawer_name VARCHAR(64) NULL COMMENT '撤回人姓名快照',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    updater_name VARCHAR(64) NOT NULL COMMENT '最后更新人姓名快照',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_announcement_code (tenant_id, announcement_code),
    UNIQUE KEY uk_common_notify_announcement_tenant (tenant_id, id),
    KEY idx_common_notify_announcement_due (tenant_id, status, publish_at),
    KEY idx_common_notify_announcement_expire (tenant_id, status, expire_at),
    KEY idx_common_notify_announcement_feed (tenant_id, status, publish_at, expire_at),
    CONSTRAINT chk_common_notify_announcement_status CHECK (status IN ('DRAFT', 'SCHEDULED', 'PUBLISHED', 'WITHDRAWN', 'EXPIRED')),
    CONSTRAINT chk_common_notify_announcement_audience CHECK (audience_type IN ('ALL', 'USER')),
    CONSTRAINT chk_common_notify_announcement_priority CHECK (priority IN ('LOW', 'NORMAL', 'HIGH', 'URGENT')),
    CONSTRAINT chk_common_notify_announcement_pinned CHECK (pinned IN (0, 1)),
    CONSTRAINT chk_common_notify_announcement_window CHECK (expire_at IS NULL OR publish_at IS NULL OR expire_at > publish_at),
    CONSTRAINT chk_common_notify_announcement_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 公告主档';

-- 14. 公告多语言内容
CREATE TABLE common_notify_announcement_i18n (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    announcement_id BIGINT NOT NULL COMMENT '公告 ID',
    locale VARCHAR(16) NOT NULL COMMENT '语言标签，如 zh-CN/en-US',
    title VARCHAR(200) NOT NULL COMMENT '纯文本标题',
    content MEDIUMTEXT NOT NULL COMMENT '服务端白名单清洗后的富文本正文',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间 UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_announcement_i18n (tenant_id, announcement_id, locale),
    CONSTRAINT fk_common_notify_announcement_i18n FOREIGN KEY (tenant_id, announcement_id)
        REFERENCES common_notify_announcement (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 公告多语言内容';

-- 15. 公告显式用户受众
CREATE TABLE common_notify_announcement_target (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    announcement_id BIGINT NOT NULL COMMENT '公告 ID',
    user_id BIGINT NOT NULL COMMENT '目标用户 ID（逻辑引用 IAM）',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_announcement_target (tenant_id, announcement_id, user_id),
    KEY idx_common_notify_announcement_target_user (tenant_id, user_id, announcement_id),
    CONSTRAINT fk_common_notify_announcement_target FOREIGN KEY (tenant_id, announcement_id)
        REFERENCES common_notify_announcement (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 公告显式用户受众';

-- 16. 公告附件
CREATE TABLE common_notify_announcement_file (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    announcement_id BIGINT NOT NULL COMMENT '公告 ID',
    file_id BIGINT NOT NULL COMMENT '文件对象 ID',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序号，小值靠前',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_announcement_file (tenant_id, announcement_id, file_id),
    KEY idx_common_notify_announcement_file_sort (tenant_id, announcement_id, sort_order),
    KEY idx_common_notify_announcement_file_file (tenant_id, file_id),
    CONSTRAINT fk_common_notify_announcement_file_ann FOREIGN KEY (tenant_id, announcement_id)
        REFERENCES common_notify_announcement (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_common_notify_announcement_file_file FOREIGN KEY (tenant_id, file_id)
        REFERENCES common_file_object (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_common_notify_announcement_file_sort CHECK (sort_order >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
  COMMENT='common 公告附件关联';

-- 17. 公告已读
CREATE TABLE common_notify_announcement_read (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    announcement_id BIGINT NOT NULL COMMENT '公告 ID',
    user_id BIGINT NOT NULL COMMENT '已读用户 ID（逻辑引用 IAM）',
    read_at DATETIME(3) NOT NULL COMMENT '首次已读时间 UTC',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间 UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_common_notify_announcement_read (tenant_id, announcement_id, user_id),
    KEY idx_common_notify_announcement_read_user (tenant_id, user_id, announcement_id),
    CONSTRAINT fk_common_notify_announcement_read FOREIGN KEY (tenant_id, announcement_id)
        REFERENCES common_notify_announcement (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci
