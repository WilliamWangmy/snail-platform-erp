-- H2 测试用 schema：覆盖 notify 子域模板/消息/收件箱/投递/偏好/公告 12 张表及公告附件外键所需的最小文件对象表，
-- 字段与 V1 迁移保持一致（MySQL 生产迁移见 main/resources/db/migration/snail_erp_common/V1__create_common_tables.sql）。
-- H2 下省略 CHECK 约束（业务层仍校验状态、枚举与长度），时间列使用 TIMESTAMP(3)，大文本使用 CLOB，JSON 列退化为 VARCHAR。
-- 不建 common_notify_channel_config：P0 仅 IN_APP，无通道配置读写。

CREATE TABLE common_file_object (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'AVAILABLE',
    CONSTRAINT uk_common_file_object_tenant UNIQUE (tenant_id, id)
);

-- 通知模板头
CREATE TABLE common_notify_template (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    template_code VARCHAR(64) NOT NULL,
    channel VARCHAR(16) NOT NULL DEFAULT 'IN_APP',
    category VARCHAR(32) NOT NULL DEFAULT 'BUSINESS',
    name VARCHAR(128) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
    active_version INT NULL,
    creator_id BIGINT NOT NULL,
    creator_name VARCHAR(64) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    updater_id BIGINT NOT NULL,
    updater_name VARCHAR(64) NOT NULL,
    update_time TIMESTAMP(3) NOT NULL,
    version INT NOT NULL DEFAULT 0,
    CONSTRAINT uk_common_notify_template_code UNIQUE (tenant_id, template_code, channel),
    CONSTRAINT uk_common_notify_template_tenant UNIQUE (tenant_id, id)
);

-- 通知模板版本
CREATE TABLE common_notify_template_version (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    template_id BIGINT NOT NULL,
    version_no INT NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
    variable_schema VARCHAR(65535) NULL,
    creator_id BIGINT NOT NULL,
    creator_name VARCHAR(64) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    updater_id BIGINT NOT NULL,
    updater_name VARCHAR(64) NOT NULL,
    update_time TIMESTAMP(3) NOT NULL,
    published_by_id BIGINT NULL,
    published_by_name VARCHAR(64) NULL,
    published_at TIMESTAMP(3) NULL,
    version INT NOT NULL DEFAULT 0,
    CONSTRAINT uk_common_notify_template_version UNIQUE (tenant_id, template_id, version_no),
    CONSTRAINT uk_common_notify_template_version_tenant UNIQUE (tenant_id, id),
    CONSTRAINT fk_common_notify_template_version_template FOREIGN KEY (tenant_id, template_id)
        REFERENCES common_notify_template (tenant_id, id)
);

-- 通知模板版本多语言内容
CREATE TABLE common_notify_template_i18n (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    version_id BIGINT NOT NULL,
    locale VARCHAR(16) NOT NULL,
    subject VARCHAR(200) NOT NULL,
    content CLOB NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    update_time TIMESTAMP(3) NOT NULL,
    CONSTRAINT uk_common_notify_template_i18n UNIQUE (tenant_id, version_id, locale),
    CONSTRAINT fk_common_notify_template_i18n_version FOREIGN KEY (tenant_id, version_id)
        REFERENCES common_notify_template_version (tenant_id, id)
);

-- 通知消息快照
CREATE TABLE common_notify_message (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    template_code VARCHAR(64) NOT NULL,
    template_version INT NULL,
    channel VARCHAR(16) NOT NULL DEFAULT 'IN_APP',
    category VARCHAR(32) NOT NULL,
    locale VARCHAR(16) NOT NULL,
    subject VARCHAR(200) NOT NULL,
    content CLOB NOT NULL,
    link_url VARCHAR(512) NULL,
    priority VARCHAR(16) NOT NULL DEFAULT 'NORMAL',
    biz_type VARCHAR(64) NULL,
    biz_id VARCHAR(64) NULL,
    dedupe_key VARCHAR(128) NULL,
    scheduled_at TIMESTAMP(3) NULL,
    expire_at TIMESTAMP(3) NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    creator_id BIGINT NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    update_time TIMESTAMP(3) NOT NULL,
    version INT NOT NULL DEFAULT 0,
    CONSTRAINT uk_common_notify_message_tenant UNIQUE (tenant_id, id),
    CONSTRAINT uk_common_notify_message_dedupe UNIQUE (tenant_id, channel, dedupe_key, locale)
);

-- 用户站内信收件箱
CREATE TABLE common_notify_inbox (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    message_id BIGINT NOT NULL,
    recipient_user_id BIGINT NOT NULL,
    read_at TIMESTAMP(3) NULL,
    archived_at TIMESTAMP(3) NULL,
    deleted_at TIMESTAMP(3) NULL,
    create_time TIMESTAMP(3) NOT NULL,
    update_time TIMESTAMP(3) NOT NULL,
    CONSTRAINT uk_common_notify_inbox_message_user UNIQUE (tenant_id, message_id, recipient_user_id),
    CONSTRAINT fk_common_notify_inbox_message FOREIGN KEY (tenant_id, message_id)
        REFERENCES common_notify_message (tenant_id, id)
);

-- 通知投递记录
CREATE TABLE common_notify_delivery (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    message_id BIGINT NOT NULL,
    recipient_user_id BIGINT NOT NULL,
    channel VARCHAR(16) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    attempt_count INT NOT NULL DEFAULT 0,
    next_retry_at TIMESTAMP(3) NULL,
    last_error VARCHAR(512) NULL,
    sent_at TIMESTAMP(3) NULL,
    create_time TIMESTAMP(3) NOT NULL,
    update_time TIMESTAMP(3) NOT NULL,
    version INT NOT NULL DEFAULT 0,
    CONSTRAINT uk_common_notify_delivery_unique UNIQUE (tenant_id, message_id, recipient_user_id, channel),
    CONSTRAINT fk_common_notify_delivery_message FOREIGN KEY (tenant_id, message_id)
        REFERENCES common_notify_message (tenant_id, id)
);

-- 用户通知偏好
CREATE TABLE common_notify_preference (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    category VARCHAR(32) NOT NULL,
    in_app_enabled TINYINT NOT NULL DEFAULT 1,
    create_time TIMESTAMP(3) NOT NULL,
    update_time TIMESTAMP(3) NOT NULL,
    version INT NOT NULL DEFAULT 0,
    CONSTRAINT uk_common_notify_preference_user UNIQUE (tenant_id, user_id, category)
);

-- 公告主档
CREATE TABLE common_notify_announcement (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    announcement_code VARCHAR(64) NOT NULL,
    category VARCHAR(32) NOT NULL DEFAULT 'NOTICE',
    priority VARCHAR(16) NOT NULL DEFAULT 'NORMAL',
    pinned TINYINT NOT NULL DEFAULT 0,
    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
    audience_type VARCHAR(16) NOT NULL DEFAULT 'ALL',
    publish_at TIMESTAMP(3) NULL,
    expire_at TIMESTAMP(3) NULL,
    published_at TIMESTAMP(3) NULL,
    withdrawn_at TIMESTAMP(3) NULL,
    publisher_id BIGINT NULL,
    publisher_name VARCHAR(64) NULL,
    withdrawer_id BIGINT NULL,
    withdrawer_name VARCHAR(64) NULL,
    creator_id BIGINT NOT NULL,
    creator_name VARCHAR(64) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    updater_id BIGINT NOT NULL,
    updater_name VARCHAR(64) NOT NULL,
    update_time TIMESTAMP(3) NOT NULL,
    version INT NOT NULL DEFAULT 0,
    CONSTRAINT uk_common_notify_announcement_code UNIQUE (tenant_id, announcement_code),
    CONSTRAINT uk_common_notify_announcement_tenant UNIQUE (tenant_id, id)
);

-- 公告多语言内容
CREATE TABLE common_notify_announcement_i18n (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    announcement_id BIGINT NOT NULL,
    locale VARCHAR(16) NOT NULL,
    title VARCHAR(200) NOT NULL,
    content CLOB NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    update_time TIMESTAMP(3) NOT NULL,
    CONSTRAINT uk_common_notify_announcement_i18n UNIQUE (tenant_id, announcement_id, locale),
    CONSTRAINT fk_common_notify_announcement_i18n FOREIGN KEY (tenant_id, announcement_id)
        REFERENCES common_notify_announcement (tenant_id, id)
);

-- 公告显式用户受众
CREATE TABLE common_notify_announcement_target (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    announcement_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    CONSTRAINT uk_common_notify_announcement_target UNIQUE (tenant_id, announcement_id, user_id),
    CONSTRAINT fk_common_notify_announcement_target FOREIGN KEY (tenant_id, announcement_id)
        REFERENCES common_notify_announcement (tenant_id, id)
);

-- 公告附件
CREATE TABLE common_notify_announcement_file (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    announcement_id BIGINT NOT NULL,
    file_id BIGINT NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    create_time TIMESTAMP(3) NOT NULL,
    CONSTRAINT uk_common_notify_announcement_file UNIQUE (tenant_id, announcement_id, file_id),
    CONSTRAINT fk_common_notify_announcement_file_ann FOREIGN KEY (tenant_id, announcement_id)
        REFERENCES common_notify_announcement (tenant_id, id),
    CONSTRAINT fk_common_notify_announcement_file_file FOREIGN KEY (tenant_id, file_id)
        REFERENCES common_file_object (tenant_id, id)
);

-- 公告已读
CREATE TABLE common_notify_announcement_read (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    announcement_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    read_at TIMESTAMP(3) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    CONSTRAINT uk_common_notify_announcement_read UNIQUE (tenant_id, announcement_id, user_id),
    CONSTRAINT fk_common_notify_announcement_read FOREIGN KEY (tenant_id, announcement_id)
        REFERENCES common_notify_announcement (tenant_id, id)
);
