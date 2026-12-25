-- HRM 目标表结构（MySQL 8.4 / InnoDB）
-- 使用 hrm_i18n_name 保存组织/岗位多语言官方名称。
-- 业务日期统一按半开区间 [start_date/valid_from, end_date/valid_to)；审计时间为 UTC。

CREATE TABLE hrm_organization (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    parent_id BIGINT NULL COMMENT '上级组织 ID；根节点为空',
    org_type VARCHAR(32) NOT NULL COMMENT '组织类型：GROUP/LEGAL_ENTITY/COMPANY/FACTORY/DEPARTMENT',
    code VARCHAR(64) NOT NULL COMMENT '组织编码，租户内唯一，创建后不可变',
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '同级排序号，越小越靠前',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0=未删除，1=已删除；HRM 业务不删除',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_org_tenant_id (tenant_id, id),
    UNIQUE KEY uk_org_code (tenant_id, code),
    KEY idx_org_parent (tenant_id, parent_id, sort_order),
    CONSTRAINT fk_org_parent FOREIGN KEY (tenant_id, parent_id)
        REFERENCES hrm_organization (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_org_type CHECK (org_type IN ('GROUP', 'LEGAL_ENTITY', 'COMPANY', 'FACTORY', 'DEPARTMENT')),
    CONSTRAINT chk_org_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_org_sort_order CHECK (sort_order >= 0),
    CONSTRAINT chk_org_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_org_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='HRM 组织主数据';

CREATE TABLE hrm_position (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    org_id BIGINT NOT NULL COMMENT '岗位归属组织 ID，创建后不可变',
    code VARCHAR(64) NOT NULL COMMENT '岗位编码，租户内唯一，创建后不可变',
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '组织内排序号',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_position_tenant_id (tenant_id, id),
    UNIQUE KEY uk_position_code (tenant_id, code),
    KEY idx_position_org (tenant_id, org_id, status, sort_order),
    CONSTRAINT fk_position_org FOREIGN KEY (tenant_id, org_id)
        REFERENCES hrm_organization (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_position_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_position_sort_order CHECK (sort_order >= 0),
    CONSTRAINT chk_position_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_position_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='HRM 岗位主数据';

CREATE TABLE hrm_employee (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    employee_no VARCHAR(64) NOT NULL COMMENT '工号，租户内唯一，创建后不可变，再次入职复用',
    name VARCHAR(128) NOT NULL COMMENT '规范姓名',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_employee_tenant_id (tenant_id, id),
    UNIQUE KEY uk_employee_no (tenant_id, employee_no),
    CONSTRAINT chk_employee_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_employee_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='HRM 员工自然人主数据';

CREATE TABLE hrm_employee_profile (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    employee_id BIGINT NOT NULL COMMENT '员工 ID，与员工一对一',
    gender_code VARCHAR(16) NULL COMMENT '性别编码',
    birth_date DATE NULL COMMENT '出生日期',
    mobile VARCHAR(32) NULL COMMENT '手机号',
    email VARCHAR(254) NULL COMMENT '电子邮箱',
    id_type VARCHAR(32) NULL COMMENT '证件类型编码',
    id_no_cipher VARBINARY(512) NULL COMMENT '证件号密文信封，含密钥版本与随机 IV',
    id_no_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '证件号 HMAC-SHA256 十六进制摘要',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_profile_tenant_id (tenant_id, id),
    UNIQUE KEY uk_profile_employee (tenant_id, employee_id),
    KEY idx_profile_id_no (tenant_id, id_type, id_no_hash),
    CONSTRAINT fk_profile_employee FOREIGN KEY (tenant_id, employee_id)
        REFERENCES hrm_employee (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_profile_id_pair CHECK (
        (id_no_cipher IS NULL AND id_no_hash IS NULL)
        OR (id_no_cipher IS NOT NULL AND id_no_hash IS NOT NULL)
    ),
    CONSTRAINT chk_profile_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_profile_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='HRM 员工敏感资料';

CREATE TABLE hrm_employment (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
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
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_employment_tenant_id (tenant_id, id),
    KEY idx_employment_employee (tenant_id, employee_id, start_date),
    KEY idx_employment_legal_entity (tenant_id, legal_entity_id, employment_status),
    CONSTRAINT fk_employment_employee FOREIGN KEY (tenant_id, employee_id)
        REFERENCES hrm_employee (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_employment_legal_entity FOREIGN KEY (tenant_id, legal_entity_id)
        REFERENCES hrm_organization (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_employment_type CHECK (employment_type IN ('FULL_TIME', 'PART_TIME', 'INTERN', 'LABOR_DISPATCH')),
    CONSTRAINT chk_employment_status CHECK (employment_status IN ('PROBATION', 'ACTIVE', 'LEFT')),
    CONSTRAINT chk_employment_period CHECK (end_date IS NULL OR end_date > start_date),
    CONSTRAINT chk_employment_probation CHECK (probation_end_date IS NULL OR probation_end_date >= start_date),
    CONSTRAINT chk_employment_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_employment_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='HRM 雇佣关系';

CREATE TABLE hrm_employee_assignment (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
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
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_assignment_tenant_id (tenant_id, id),
    KEY idx_assignment_employee (tenant_id, employee_id, valid_from, valid_to),
    KEY idx_assignment_org (tenant_id, org_id, valid_from, valid_to),
    KEY idx_assignment_report_to (tenant_id, report_to_assignment_id, valid_to),
    KEY idx_assignment_employment (tenant_id, employment_id),
    KEY idx_assignment_position (tenant_id, position_id, valid_from, valid_to),
    CONSTRAINT fk_assignment_employee FOREIGN KEY (tenant_id, employee_id)
        REFERENCES hrm_employee (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_assignment_employment FOREIGN KEY (tenant_id, employment_id)
        REFERENCES hrm_employment (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_assignment_org FOREIGN KEY (tenant_id, org_id)
        REFERENCES hrm_organization (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_assignment_position FOREIGN KEY (tenant_id, position_id)
        REFERENCES hrm_position (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_assignment_report_to FOREIGN KEY (tenant_id, report_to_assignment_id)
        REFERENCES hrm_employee_assignment (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_assignment_primary CHECK (is_primary IN (0, 1)),
    CONSTRAINT chk_assignment_period CHECK (valid_to IS NULL OR valid_to > valid_from),
    CONSTRAINT chk_assignment_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_assignment_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='HRM 有效期任职';

CREATE TABLE hrm_employee_change (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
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
    create_time DATETIME(3) NOT NULL COMMENT '异动记录创建时间，UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_change_tenant_id (tenant_id, id),
    UNIQUE KEY uk_change_request (tenant_id, request_id),
    KEY idx_change_employee (tenant_id, employee_id, effective_date, id),
    KEY idx_change_from_employment (tenant_id, from_employment_id),
    KEY idx_change_to_employment (tenant_id, to_employment_id),
    KEY idx_change_from_assignment (tenant_id, from_primary_assignment_id),
    KEY idx_change_to_assignment (tenant_id, to_primary_assignment_id),
    CONSTRAINT fk_change_employee FOREIGN KEY (tenant_id, employee_id)
        REFERENCES hrm_employee (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_change_from_employment FOREIGN KEY (tenant_id, from_employment_id)
        REFERENCES hrm_employment (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_change_to_employment FOREIGN KEY (tenant_id, to_employment_id)
        REFERENCES hrm_employment (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_change_from_assignment FOREIGN KEY (tenant_id, from_primary_assignment_id)
        REFERENCES hrm_employee_assignment (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_change_to_assignment FOREIGN KEY (tenant_id, to_primary_assignment_id)
        REFERENCES hrm_employee_assignment (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_change_type CHECK (change_type IN ('ONBOARD', 'REGULARIZE', 'TRANSFER', 'OFFBOARD')),
    CONSTRAINT chk_change_from_status CHECK (from_status IS NULL OR from_status IN ('PROBATION', 'ACTIVE', 'LEFT')),
    CONSTRAINT chk_change_to_status CHECK (to_status IS NULL OR to_status IN ('PROBATION', 'ACTIVE', 'LEFT'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='HRM 已生效人事异动流水';

CREATE TABLE hrm_i18n_name (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    resource_type VARCHAR(32) NOT NULL COMMENT '资源类型：ORGANIZATION/POSITION',
    resource_id BIGINT NOT NULL COMMENT '组织或岗位主键 ID；多态引用',
    locale VARCHAR(35) NOT NULL COMMENT '规范化 BCP 47 语言标签',
    name VARCHAR(255) NOT NULL COMMENT '该语言下的资源名称',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_i18n_name_tenant_id (tenant_id, id),
    UNIQUE KEY uk_i18n_name_resource_locale (tenant_id, resource_type, resource_id, locale),
    CONSTRAINT chk_i18n_name_resource_type CHECK (resource_type IN ('ORGANIZATION', 'POSITION')),
    CONSTRAINT chk_i18n_name_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_i18n_name_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='HRM 组织、岗位多语言名称';
