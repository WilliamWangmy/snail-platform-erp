-- H2 测试用 schema：仅覆盖文件子域两张表，字段与 V1 迁移保持一致（MySQL 生产迁移见 main/resources）。
-- H2 2.4.240 在非建表会话执行带 CHECK 约束的插入时会误报 Check constraint invalid（23514），
-- 测试 schema 省略 CHECK 约束；生产迁移保留约束，业务层仍校验状态、大小与版本规则。
CREATE TABLE common_file_object (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    storage_provider VARCHAR(32) NOT NULL DEFAULT 'S3',
    storage_bucket VARCHAR(128) NOT NULL,
    object_key VARCHAR(512) NOT NULL,
    original_name VARCHAR(255) NOT NULL,
    extension VARCHAR(32) NOT NULL DEFAULT '',
    content_type VARCHAR(128) NOT NULL,
    size_bytes BIGINT NOT NULL DEFAULT 0,
    sha256 CHAR(64) NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'INIT',
    uploader_id BIGINT NOT NULL,
    expire_at TIMESTAMP(3) NULL,
    available_at TIMESTAMP(3) NULL,
    deleted_at TIMESTAMP(3) NULL,
    delete_reason VARCHAR(32) NULL,
    object_deleted_at TIMESTAMP(3) NULL,
    create_time TIMESTAMP(3) NOT NULL,
    update_time TIMESTAMP(3) NOT NULL,
    version INT NOT NULL DEFAULT 0,
    CONSTRAINT uk_common_file_object_key UNIQUE (tenant_id, object_key),
    CONSTRAINT uk_common_file_tenant UNIQUE (tenant_id, id)
);

CREATE TABLE common_file_binding (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    file_id BIGINT NOT NULL,
    biz_type VARCHAR(64) NOT NULL,
    biz_id VARCHAR(64) NOT NULL,
    usage_type VARCHAR(32) NOT NULL DEFAULT 'ATTACHMENT',
    created_by BIGINT NOT NULL,
    create_time TIMESTAMP(3) NOT NULL,
    CONSTRAINT uk_common_file_binding_unique UNIQUE (tenant_id, file_id, biz_type, biz_id, usage_type),
    CONSTRAINT fk_common_file_binding_file FOREIGN KEY (tenant_id, file_id)
        REFERENCES common_file_object (tenant_id, id)
);
