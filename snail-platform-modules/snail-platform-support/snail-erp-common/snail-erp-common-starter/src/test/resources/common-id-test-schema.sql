-- H2 测试用 schema：仅覆盖 id 子域两张表，字段与 V1 迁移保持一致（MySQL 生产迁移见 main/resources）。
-- H2 2.4.240 在非建表会话执行带 CHECK 约束的插入时会误报 Check constraint invalid（23514），
-- 测试 schema 省略 CHECK 约束；生产迁移保留约束，业务层仍校验序号长度、步长、重置周期等规则。
CREATE TABLE common_id_rule (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    rule_code VARCHAR(64) NOT NULL,
    name VARCHAR(128) NOT NULL,
    biz_type VARCHAR(64) NOT NULL,
    prefix VARCHAR(32) NOT NULL DEFAULT '',
    suffix VARCHAR(32) NOT NULL DEFAULT '',
    date_pattern VARCHAR(32) NOT NULL DEFAULT '',
    seq_length INT NOT NULL,
    reset_cycle VARCHAR(16) NOT NULL DEFAULT 'NONE',
    step_size INT NOT NULL DEFAULT 100,
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED',
    creator_id BIGINT NOT NULL,
    creator_name VARCHAR(64) NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    updater_id BIGINT NOT NULL,
    updater_name VARCHAR(64) NOT NULL,
    update_time TIMESTAMP(3) NOT NULL,
    version INT NOT NULL DEFAULT 0,
    CONSTRAINT uk_common_id_rule_code UNIQUE (tenant_id, rule_code),
    CONSTRAINT uk_common_id_rule_tenant UNIQUE (tenant_id, id)
);

CREATE TABLE common_id_segment (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    rule_id BIGINT NOT NULL,
    cycle_key VARCHAR(16) NOT NULL DEFAULT '',
    allocated_max BIGINT NOT NULL,
    step_size INT NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    update_time TIMESTAMP(3) NOT NULL,
    version INT NOT NULL DEFAULT 0,
    CONSTRAINT uk_common_id_segment_cycle UNIQUE (tenant_id, rule_id, cycle_key),
    CONSTRAINT fk_common_id_segment_rule FOREIGN KEY (tenant_id, rule_id)
        REFERENCES common_id_rule (tenant_id, id)
);
