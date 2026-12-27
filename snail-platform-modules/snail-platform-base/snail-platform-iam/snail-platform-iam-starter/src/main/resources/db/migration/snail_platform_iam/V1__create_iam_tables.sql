-- IAM 目标表结构（MySQL 8.4 / InnoDB）
-- 平台级表：iam_tenant / iam_idp_issuer / iam_client / iam_permission / iam_sso_provider
--   不设 tenant_id，须加入 snail.data.tenant.platform-tables 白名单以绕过租户行过滤。
-- 租户级表：统一带 tenant_id NOT NULL、uk_<table>_tenant_id (tenant_id, id) 复合唯一键，
--   同 Schema 外键一律采用 (tenant_id, 引用列) 复合形式；跨 Schema（HRM）仅逻辑引用不建外键。
-- 时间列统一 UTC；业务主键 BIGINT 自增；审计快照与乐观锁沿用 HRM 规范。

-- ============================================================================
-- 一、平台级表
-- ============================================================================

CREATE TABLE iam_tenant (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '租户 ID',
    code VARCHAR(64) NOT NULL COMMENT '租户编码，全局唯一，创建后不可变',
    name VARCHAR(128) NOT NULL COMMENT '租户显示名',
    default_legal_entity_id BIGINT NULL COMMENT '默认法人组织 ID，HRM 组织 ID 的逻辑引用',
    default_issuer_code VARCHAR(64) NULL COMMENT '默认可信发行方编码，引用 iam_idp_issuer.code',
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记：0=未删除，1=已删除',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_code (code),
    CONSTRAINT chk_tenant_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_tenant_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_tenant_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 租户主档';

CREATE TABLE iam_idp_issuer (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    code VARCHAR(64) NOT NULL COMMENT '发行方逻辑编码，与 snail.security.issuers.<name> 对应',
    issuer_role VARCHAR(24) NOT NULL DEFAULT 'PRIMARY' COMMENT '发行方用途：PRIMARY/EXTERNAL_BROKER/EXTERNAL_API',
    issuer_uri VARCHAR(512) NOT NULL COMMENT '可信 iss 精确值，生产必须 HTTPS',
    jwk_set_uri VARCHAR(512) NOT NULL COMMENT 'JWK Set 地址，只能来自配置不得由令牌拼接',
    audiences JSON NOT NULL COMMENT '接受的 aud 精确值集合',
    algorithms JSON NOT NULL COMMENT '签名算法白名单，仅非对称算法',
    clock_skew_ms INT NOT NULL DEFAULT 30000 COMMENT '校验 exp/nbf/iat 的时钟偏差毫秒数',
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_issuer_code (code),
    UNIQUE KEY uk_issuer_uri (issuer_uri),
    CONSTRAINT chk_issuer_role CHECK (issuer_role IN ('PRIMARY', 'EXTERNAL_BROKER', 'EXTERNAL_API')),
    CONSTRAINT chk_issuer_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_issuer_clock_skew CHECK (clock_skew_ms >= 0 AND clock_skew_ms <= 300000),
    CONSTRAINT chk_issuer_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_issuer_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 可信令牌发行方配置';

CREATE TABLE iam_client (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    issuer_code VARCHAR(64) NOT NULL COMMENT '所属发行方编码，引用 iam_idp_issuer.code',
    client_id VARCHAR(128) NOT NULL COMMENT 'OIDC 客户端标识，与令牌 client_id 声明一致',
    name VARCHAR(128) NOT NULL COMMENT '客户端显示名',
    principal_type VARCHAR(16) NOT NULL COMMENT '签发主体类型：USER/CLIENT',
    redirect_uris JSON NOT NULL COMMENT '允许的登录回调地址精确白名单，禁止通配符',
    post_logout_redirect_uris JSON NULL COMMENT '单点登出后允许跳转的地址精确白名单',
    allowed_grant_types JSON NULL COMMENT '允许的 OAuth2 授权模式，缺省由应用层约束为 authorization_code',
    pkce_required TINYINT NOT NULL DEFAULT 1 COMMENT '是否强制 PKCE：1=是，0=否；仅可信机密客户端可关闭',
    default_audiences JSON NULL COMMENT '该客户端默认签发的 aud 集合',
    access_token_lifetime_sec INT NULL COMMENT '访问令牌有效期秒数，空表示沿用发行方默认策略',
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_client_issuer_client (issuer_code, client_id),
    CONSTRAINT fk_client_issuer FOREIGN KEY (issuer_code)
        REFERENCES iam_idp_issuer (code)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_client_principal_type CHECK (principal_type IN ('USER', 'CLIENT')),
    CONSTRAINT chk_client_pkce_required CHECK (pkce_required IN (0, 1)),
    CONSTRAINT chk_client_token_lifetime CHECK (access_token_lifetime_sec IS NULL OR access_token_lifetime_sec > 0),
    CONSTRAINT chk_client_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_client_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_client_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM OIDC 客户端目录';

CREATE TABLE iam_permission (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    code VARCHAR(128) NOT NULL COMMENT '全域权限码：<domain>:<resource>:<action>，如 hrm:org:view',
    domain VARCHAR(64) NOT NULL COMMENT '业务域，如 hrm/finance/mdm',
    resource VARCHAR(64) NOT NULL COMMENT '资源，如 org/employee',
    action VARCHAR(64) NOT NULL COMMENT '动作，如 view/create/update/delete/approve',
    description VARCHAR(255) NULL COMMENT '权限说明',
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_permission_code (code),
    KEY idx_permission_domain (domain, resource, status),
    CONSTRAINT chk_permission_code_format CHECK (code LIKE '%:%:%'),
    CONSTRAINT chk_permission_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_permission_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_permission_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 全域权限码注册中心';

CREATE TABLE iam_sso_provider (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    code VARCHAR(64) NOT NULL COMMENT '身份提供方编码，全局唯一，如 wecom/dingtalk/feishu/corp_oidc',
    provider_type VARCHAR(24) NOT NULL COMMENT '提供方类型：OIDC/SAML/LDAP/CAS/WECHAT_WORK/DINGTALK/FEISHU/WECHAT_OPEN',
    display_name VARCHAR(128) NOT NULL COMMENT '登录页展示名称',
    issuer_code VARCHAR(64) NULL COMMENT '关联的可信发行方编码，引用 iam_idp_issuer.code；联邦代理场景使用',
    authorization_url VARCHAR(512) NULL COMMENT '授权端点，OIDC/OAuth2 使用',
    token_url VARCHAR(512) NULL COMMENT '令牌端点，OIDC/OAuth2 使用',
    userinfo_url VARCHAR(512) NULL COMMENT '用户信息端点，OIDC/OAuth2 使用',
    metadata_url VARCHAR(512) NULL COMMENT 'SAML IdP 元数据或 OIDC discovery 地址',
    client_id VARCHAR(128) NULL COMMENT '在外部身份提供方注册的客户端 ID',
    client_secret_cipher VARBINARY(512) NULL COMMENT '客户端密钥密文信封，含密钥版本与随机 IV；明文禁止落库',
    key_version INT NOT NULL DEFAULT 1 COMMENT 'Vault 密钥版本号',
    scopes VARCHAR(512) NULL COMMENT '请求的 OAuth2/OIDC scope 列表',
    attribute_mapping JSON NULL COMMENT '外部声明到内部字段映射：sub/email/name/tenant/legal_entity',
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sso_provider_code (code),
    CONSTRAINT fk_sso_provider_issuer FOREIGN KEY (issuer_code)
        REFERENCES iam_idp_issuer (code)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_sso_provider_type CHECK (provider_type IN ('OIDC', 'SAML', 'LDAP', 'CAS', 'WECHAT_WORK', 'DINGTALK', 'FEISHU', 'WECHAT_OPEN')),
    CONSTRAINT chk_sso_provider_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_sso_provider_secret_version CHECK (key_version > 0),
    CONSTRAINT chk_sso_provider_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_sso_provider_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 第三方登录与外部身份提供方目录';

-- ============================================================================
-- 二、租户级表：身份与账号
-- ============================================================================

CREATE TABLE iam_account (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    account_type VARCHAR(16) NOT NULL DEFAULT 'INTERNAL' COMMENT '账号类型：INTERNAL/EXTERNAL/SERVICE',
    employee_id BIGINT NULL COMMENT 'HRM 员工 ID，跨 Schema 逻辑引用；外部/服务账号为空',
    employee_no VARCHAR(64) NULL COMMENT '工号快照',
    username VARCHAR(128) NOT NULL COMMENT '登录名，租户内唯一',
    display_name VARCHAR(64) NOT NULL COMMENT '显示名，与 display_name 声明一致，不超过 64 字符',
    keycloak_sub VARCHAR(255) NULL COMMENT 'Keycloak 用户 sub，租户内唯一',
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING_ACTIVATION' COMMENT '状态：PENDING_ACTIVATION/ACTIVE/DISABLED/LOCKED',
    locale VARCHAR(35) NULL COMMENT '规范化 BCP 47 语言标签',
    time_zone VARCHAR(64) NULL COMMENT 'IANA 时区标识',
    email VARCHAR(254) NULL COMMENT '电子邮箱',
    mobile VARCHAR(32) NULL COMMENT '手机号',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_account_tenant_id (tenant_id, id),
    UNIQUE KEY uk_account_username (tenant_id, username),
    UNIQUE KEY uk_account_sub (tenant_id, keycloak_sub),
    UNIQUE KEY uk_account_employee (tenant_id, employee_id),
    KEY idx_account_status (tenant_id, status),
    CONSTRAINT chk_account_type CHECK (account_type IN ('INTERNAL', 'EXTERNAL', 'SERVICE')),
    CONSTRAINT chk_account_status CHECK (status IN ('PENDING_ACTIVATION', 'ACTIVE', 'DISABLED', 'LOCKED')),
    CONSTRAINT chk_account_display_name CHECK (CHAR_LENGTH(TRIM(display_name)) BETWEEN 1 AND 64),
    CONSTRAINT chk_account_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_account_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 账号主档';

CREATE TABLE iam_account_credential (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    account_id BIGINT NOT NULL COMMENT '账号 ID',
    credential_type VARCHAR(16) NOT NULL COMMENT '凭据类型：PASSWORD/TOTP/EXTERNAL',
    secret_cipher VARBINARY(512) NULL COMMENT '凭据密文信封，含密钥版本与随机 IV；明文密码禁止落库',
    secret_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT '凭据 HMAC-SHA256 摘要',
    key_version INT NOT NULL DEFAULT 1 COMMENT 'Vault 密钥版本号',
    failed_attempts INT NOT NULL DEFAULT 0 COMMENT '连续失败次数',
    locked_until DATETIME(3) NULL COMMENT '锁定到期时间，UTC',
    last_changed_at DATETIME(3) NULL COMMENT '最近一次凭据变更时间，UTC',
    password_changed_at DATETIME(3) NULL COMMENT '最近一次密码修改时间，UTC；用于计算密码有效期',
    password_expires_at DATETIME(3) NULL COMMENT '密码到期时间，UTC；到期后强制修改，空表示不强制过期',
    must_change_password TINYINT NOT NULL DEFAULT 0 COMMENT '是否强制下次登录修改密码：1=是，0=否；首次激活/管理员重置/密码过期/疑似泄露后置 1',
    forced_change_reason VARCHAR(32) NULL COMMENT '强制改密原因：FIRST_LOGIN/ADMIN_RESET/POLICY_EXPIRED/COMPROMISED；must_change_password=0 时为空',
    password_set_source VARCHAR(24) NULL COMMENT '最近一次密码设置来源：INITIAL/USER/ADMIN_RESET/EXPIRED',
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态：ACTIVE/DISABLED/EXPIRED',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_credential_tenant_id (tenant_id, id),
    UNIQUE KEY uk_credential_account_type (tenant_id, account_id, credential_type),
    CONSTRAINT fk_credential_account FOREIGN KEY (tenant_id, account_id)
        REFERENCES iam_account (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_credential_type CHECK (credential_type IN ('PASSWORD', 'TOTP', 'EXTERNAL')),
    CONSTRAINT chk_credential_status CHECK (status IN ('ACTIVE', 'DISABLED', 'EXPIRED')),
    CONSTRAINT chk_credential_secret_pair CHECK (
        (secret_cipher IS NULL AND secret_hash IS NULL)
        OR (secret_cipher IS NOT NULL AND secret_hash IS NOT NULL)
    ),
    CONSTRAINT chk_credential_password_secret CHECK (
        credential_type <> 'PASSWORD' OR secret_cipher IS NOT NULL
    ),
    CONSTRAINT chk_credential_must_change CHECK (must_change_password IN (0, 1)),
    CONSTRAINT chk_credential_forced_reason CHECK (
        (must_change_password = 1 AND forced_change_reason IS NOT NULL)
        OR (must_change_password = 0 AND forced_change_reason IS NULL)
    ),
    CONSTRAINT chk_credential_forced_reason_enum CHECK (
        forced_change_reason IS NULL
        OR forced_change_reason IN ('FIRST_LOGIN', 'ADMIN_RESET', 'POLICY_EXPIRED', 'COMPROMISED')
    ),
    CONSTRAINT chk_credential_password_source CHECK (
        password_set_source IS NULL
        OR password_set_source IN ('INITIAL', 'USER', 'ADMIN_RESET', 'EXPIRED')
    ),
    CONSTRAINT chk_credential_key_version CHECK (key_version > 0),
    CONSTRAINT chk_credential_failed_attempts CHECK (failed_attempts >= 0),
    CONSTRAINT chk_credential_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_credential_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 账号凭据、锁定与强制改密策略';

CREATE TABLE iam_password_history (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    account_id BIGINT NOT NULL COMMENT '账号 ID',
    credential_id BIGINT NOT NULL COMMENT '凭据 ID',
    secret_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '历史密码 HMAC-SHA256 摘要，与当前凭据同算法；禁止明文与密文落此表',
    key_version INT NOT NULL COMMENT '计算摘要时使用的 Vault 密钥版本号',
    change_source VARCHAR(24) NOT NULL COMMENT '密码设置来源：INITIAL/USER/ADMIN_RESET/EXPIRED',
    changed_at DATETIME(3) NOT NULL COMMENT '密码变更时刻，UTC',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_password_history_tenant_id (tenant_id, id),
    KEY idx_password_history_lookup (tenant_id, account_id, changed_at, id),
    CONSTRAINT fk_password_history_account FOREIGN KEY (tenant_id, account_id)
        REFERENCES iam_account (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_password_history_credential FOREIGN KEY (tenant_id, credential_id)
        REFERENCES iam_account_credential (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_password_history_source CHECK (change_source IN ('INITIAL', 'USER', 'ADMIN_RESET', 'EXPIRED')),
    CONSTRAINT chk_password_history_key_version CHECK (key_version > 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 密码历史摘要，用于防复用校验';

CREATE TABLE iam_account_tenant (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    account_id BIGINT NOT NULL COMMENT '账号 ID',
    legal_entity_id BIGINT NOT NULL COMMENT '法人组织 ID，HRM LEGAL_ENTITY 的逻辑引用；用于签发 legal_entity_id',
    is_primary TINYINT NOT NULL DEFAULT 0 COMMENT '是否主法人：1=是，0=否；同一账号同租户仅一个主法人',
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_account_tenant_id (tenant_id, id),
    UNIQUE KEY uk_account_tenant_entity (tenant_id, account_id, legal_entity_id),
    KEY idx_account_tenant_primary (tenant_id, account_id, is_primary, status),
    CONSTRAINT fk_account_tenant_account FOREIGN KEY (tenant_id, account_id)
        REFERENCES iam_account (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_account_tenant_primary CHECK (is_primary IN (0, 1)),
    CONSTRAINT chk_account_tenant_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_account_tenant_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_account_tenant_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 账号租户与法人归属';

CREATE TABLE iam_org_snapshot (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    org_id BIGINT NOT NULL COMMENT 'HRM 组织 ID，跨 Schema 逻辑引用',
    parent_org_id BIGINT NULL COMMENT '上级 HRM 组织 ID；根节点为空',
    legal_entity_id BIGINT NULL COMMENT '所属法人组织 ID',
    org_type VARCHAR(32) NOT NULL COMMENT '组织类型：GROUP/LEGAL_ENTITY/COMPANY/FACTORY/DEPARTMENT',
    code VARCHAR(64) NOT NULL COMMENT 'HRM 组织编码快照',
    status VARCHAR(16) NOT NULL COMMENT '同步状态：ENABLED/DISABLED',
    materialized_path VARCHAR(512) NULL COMMENT '物化路径，如 /1/2/3/，用于部门子树数据权限',
    org_name VARCHAR(128) NULL COMMENT '默认语言组织名称快照',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_org_snapshot_tenant_id (tenant_id, id),
    UNIQUE KEY uk_org_snapshot_org (tenant_id, org_id),
    KEY idx_org_snapshot_parent (tenant_id, parent_org_id),
    KEY idx_org_snapshot_path (tenant_id, materialized_path),
    KEY idx_org_snapshot_entity (tenant_id, legal_entity_id),
    CONSTRAINT chk_org_snapshot_type CHECK (org_type IN ('GROUP', 'LEGAL_ENTITY', 'COMPANY', 'FACTORY', 'DEPARTMENT')),
    CONSTRAINT chk_org_snapshot_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_org_snapshot_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_org_snapshot_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM HRM 组织映射快照';

-- ============================================================================
-- 三、租户级表：权限基座
-- ============================================================================

CREATE TABLE iam_role (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    code VARCHAR(64) NOT NULL COMMENT '角色编码，租户内唯一，创建后不可变',
    name VARCHAR(128) NOT NULL COMMENT '角色显示名',
    role_type VARCHAR(16) NOT NULL DEFAULT 'BUSINESS' COMMENT '角色类型：TENANT/BUSINESS',
    data_scope_default VARCHAR(32) NOT NULL DEFAULT 'SELF' COMMENT '默认数据范围：ALL/SELF/DEPARTMENT/DEPARTMENT_WITH_CHILDREN/ORGANIZATIONS/CUSTOMERS',
    description VARCHAR(255) NULL COMMENT '角色说明',
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_tenant_id (tenant_id, id),
    UNIQUE KEY uk_role_code (tenant_id, code),
    CONSTRAINT chk_role_type CHECK (role_type IN ('TENANT', 'BUSINESS')),
    CONSTRAINT chk_role_data_scope CHECK (data_scope_default IN ('ALL', 'SELF', 'DEPARTMENT', 'DEPARTMENT_WITH_CHILDREN', 'ORGANIZATIONS', 'CUSTOMERS')),
    CONSTRAINT chk_role_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_role_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_role_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 角色主档';

CREATE TABLE iam_role_permission (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    role_id BIGINT NOT NULL COMMENT '角色 ID',
    permission_code VARCHAR(128) NOT NULL COMMENT '全域权限码，引用 iam_permission.code',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_permission_tenant_id (tenant_id, id),
    UNIQUE KEY uk_role_permission_grant (tenant_id, role_id, permission_code),
    KEY idx_role_permission_code (tenant_id, permission_code),
    CONSTRAINT fk_role_permission_role FOREIGN KEY (tenant_id, role_id)
        REFERENCES iam_role (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_role_permission_code FOREIGN KEY (permission_code)
        REFERENCES iam_permission (code)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_role_permission_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_role_permission_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 角色与权限码授权';

CREATE TABLE iam_account_role (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    account_id BIGINT NOT NULL COMMENT '账号 ID',
    role_id BIGINT NOT NULL COMMENT '角色 ID',
    grant_scope VARCHAR(16) NOT NULL DEFAULT 'TENANT' COMMENT '授权范围：TENANT/ORGANIZATION',
    scope_org_id BIGINT NULL COMMENT 'ORGANIZATION 范围时的组织 ID；TENANT 范围为空',
    grant_source VARCHAR(16) NOT NULL DEFAULT 'MANUAL' COMMENT '授权来源：MANUAL/HRM_EVENT/APPROVAL',
    valid_from DATETIME(3) NULL COMMENT '授权生效时间，UTC；空表示立即生效',
    valid_to DATETIME(3) NULL COMMENT '授权失效时间，UTC；空表示长期有效',
    revoked_at DATETIME(3) NULL COMMENT '撤销时间，UTC',
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态：ACTIVE/REVOKED',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_account_role_tenant_id (tenant_id, id),
    UNIQUE KEY uk_account_role_grant (tenant_id, account_id, role_id, grant_scope, scope_org_id),
    KEY idx_account_role_account (tenant_id, account_id, status),
    KEY idx_account_role_role (tenant_id, role_id, status),
    CONSTRAINT fk_account_role_account FOREIGN KEY (tenant_id, account_id)
        REFERENCES iam_account (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_account_role_role FOREIGN KEY (tenant_id, role_id)
        REFERENCES iam_role (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_account_role_scope CHECK (grant_scope IN ('TENANT', 'ORGANIZATION')),
    CONSTRAINT chk_account_role_scope_org CHECK (
        (grant_scope = 'ORGANIZATION' AND scope_org_id IS NOT NULL)
        OR (grant_scope = 'TENANT' AND scope_org_id IS NULL)
    ),
    CONSTRAINT chk_account_role_source CHECK (grant_source IN ('MANUAL', 'HRM_EVENT', 'APPROVAL')),
    CONSTRAINT chk_account_role_status CHECK (status IN ('ACTIVE', 'REVOKED')),
    CONSTRAINT chk_account_role_period CHECK (valid_to IS NULL OR valid_from IS NULL OR valid_to > valid_from),
    CONSTRAINT chk_account_role_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_account_role_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 账号角色授权';

CREATE TABLE iam_data_permission_rule (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    principal_type VARCHAR(16) NOT NULL COMMENT '规则主体类型：ACCOUNT/ROLE',
    principal_id BIGINT NOT NULL COMMENT '账号 ID 或角色 ID',
    domain VARCHAR(64) NOT NULL COMMENT '业务域，如 hrm/finance/mdm',
    resource_type VARCHAR(64) NOT NULL COMMENT '资源类型，如 ORGANIZATION/CUSTOMER/ORDER',
    scope_type VARCHAR(32) NOT NULL COMMENT '结构化范围：ALL/SELF/DEPARTMENT/DEPARTMENT_WITH_CHILDREN/ORGANIZATIONS/CUSTOMERS',
    scope_ids JSON NULL COMMENT '集合类范围的 ID 数组；仅 ORGANIZATIONS/CUSTOMERS 必填',
    priority INT NOT NULL DEFAULT 100 COMMENT '规则优先级，数值越小越优先',
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
    valid_from DATETIME(3) NULL COMMENT '生效时间，UTC',
    valid_to DATETIME(3) NULL COMMENT '失效时间，UTC',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_data_rule_tenant_id (tenant_id, id),
    KEY idx_data_rule_lookup (tenant_id, principal_type, principal_id, domain, resource_type, status, priority),
    CONSTRAINT chk_data_rule_principal CHECK (principal_type IN ('ACCOUNT', 'ROLE')),
    CONSTRAINT chk_data_rule_scope CHECK (scope_type IN ('ALL', 'SELF', 'DEPARTMENT', 'DEPARTMENT_WITH_CHILDREN', 'ORGANIZATIONS', 'CUSTOMERS')),
    CONSTRAINT chk_data_rule_scope_ids CHECK (
        (scope_type IN ('ORGANIZATIONS', 'CUSTOMERS') AND scope_ids IS NOT NULL)
        OR (scope_type NOT IN ('ORGANIZATIONS', 'CUSTOMERS') AND scope_ids IS NULL)
    ),
    CONSTRAINT chk_data_rule_priority CHECK (priority >= 0),
    CONSTRAINT chk_data_rule_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_data_rule_period CHECK (valid_to IS NULL OR valid_from IS NULL OR valid_to > valid_from),
    CONSTRAINT chk_data_rule_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_data_rule_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 结构化数据权限规则';

CREATE TABLE iam_i18n_name (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    resource_type VARCHAR(32) NOT NULL COMMENT '资源类型：ROLE/PERMISSION',
    resource_code VARCHAR(128) NOT NULL COMMENT '角色编码或权限码；多态引用',
    locale VARCHAR(35) NOT NULL COMMENT '规范化 BCP 47 语言标签',
    name VARCHAR(255) NOT NULL COMMENT '该语言下的资源显示名',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_i18n_name_tenant_id (tenant_id, id),
    UNIQUE KEY uk_i18n_name_resource_locale (tenant_id, resource_type, resource_code, locale),
    CONSTRAINT chk_i18n_name_resource_type CHECK (resource_type IN ('ROLE', 'PERMISSION')),
    CONSTRAINT chk_i18n_name_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_i18n_name_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 角色与权限码多语言名称';

-- ============================================================================
-- 四、租户级表：SSO 与第三方登录
-- ============================================================================

CREATE TABLE iam_tenant_sso_binding (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    provider_code VARCHAR(64) NOT NULL COMMENT '身份提供方编码，引用 iam_sso_provider.code',
    enabled TINYINT NOT NULL DEFAULT 1 COMMENT '该租户是否启用此登录方式：1=是，0=否',
    auto_link_by_verified_email TINYINT NOT NULL DEFAULT 0 COMMENT '是否允许按已验证邮箱自动关联既有账号：1=是，0=否；默认关闭防账号劫持',
    allow_registration TINYINT NOT NULL DEFAULT 0 COMMENT '是否允许外部身份首次登录自动开户：1=是，0=否',
    default_role_code VARCHAR(64) NULL COMMENT '自动开户时授予的租户默认角色编码',
    allowed_org_ids JSON NULL COMMENT '允许登录的外部组织范围；空表示不限制',
    attribute_mapping_override JSON NULL COMMENT '租户级属性映射覆盖，优先于 iam_sso_provider.attribute_mapping',
    status VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_sso_binding_tenant_id (tenant_id, id),
    UNIQUE KEY uk_tenant_sso_binding_provider (tenant_id, provider_code),
    CONSTRAINT fk_tenant_sso_binding_provider FOREIGN KEY (provider_code)
        REFERENCES iam_sso_provider (code)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_tenant_sso_enabled CHECK (enabled IN (0, 1)),
    CONSTRAINT chk_tenant_sso_auto_link CHECK (auto_link_by_verified_email IN (0, 1)),
    CONSTRAINT chk_tenant_sso_registration CHECK (allow_registration IN (0, 1)),
    CONSTRAINT chk_tenant_sso_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_tenant_sso_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_tenant_sso_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 租户 SSO 登录方式与关联策略';

CREATE TABLE iam_account_identity (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    account_id BIGINT NOT NULL COMMENT 'IAM 内部账号 ID',
    provider_code VARCHAR(64) NOT NULL COMMENT '身份提供方编码，引用 iam_sso_provider.code',
    external_sub VARCHAR(255) NOT NULL COMMENT '外部身份唯一标识，如 oidc sub / 企微 userid',
    external_username VARCHAR(255) NULL COMMENT '外部登录名快照',
    external_email VARCHAR(254) NULL COMMENT '外部邮箱快照',
    external_email_verified TINYINT NOT NULL DEFAULT 0 COMMENT '外部邮箱是否已由提供方验证：1=是，0=否',
    external_display_name VARCHAR(128) NULL COMMENT '外部显示名快照',
    link_source VARCHAR(24) NOT NULL COMMENT '绑定来源：MANUAL/ADMIN_LINK/AUTO_FIRST_LOGIN/SCIM',
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT '绑定状态：ACTIVE/REVOKED',
    linked_at DATETIME(3) NOT NULL COMMENT '绑定时间，UTC',
    last_login_at DATETIME(3) NULL COMMENT '最近一次经该外部身份登录时间，UTC',
    revoked_at DATETIME(3) NULL COMMENT '解绑时间，UTC',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    updater_id BIGINT NOT NULL COMMENT '最后更新人 ID',
    update_time DATETIME(3) NOT NULL COMMENT '最后更新时间，UTC',
    deleted TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_account_identity_tenant_id (tenant_id, id),
    UNIQUE KEY uk_account_identity_external (tenant_id, provider_code, external_sub),
    KEY idx_account_identity_account (tenant_id, account_id, status),
    KEY idx_account_identity_email (tenant_id, provider_code, external_email),
    CONSTRAINT fk_account_identity_account FOREIGN KEY (tenant_id, account_id)
        REFERENCES iam_account (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_account_identity_provider FOREIGN KEY (provider_code)
        REFERENCES iam_sso_provider (code)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_account_identity_source CHECK (link_source IN ('MANUAL', 'ADMIN_LINK', 'AUTO_FIRST_LOGIN', 'SCIM')),
    CONSTRAINT chk_account_identity_status CHECK (status IN ('ACTIVE', 'REVOKED')),
    CONSTRAINT chk_account_identity_verified CHECK (external_email_verified IN (0, 1)),
    CONSTRAINT chk_account_identity_revoke CHECK (
        (status = 'REVOKED' AND revoked_at IS NOT NULL)
        OR (status = 'ACTIVE' AND revoked_at IS NULL)
    ),
    CONSTRAINT chk_account_identity_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_account_identity_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 账号与外部身份绑定关系';

CREATE TABLE iam_sso_session (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    account_id BIGINT NOT NULL COMMENT '账号 ID',
    issuer_code VARCHAR(64) NOT NULL COMMENT '签发该会话的发行方编码，引用 iam_idp_issuer.code',
    client_id VARCHAR(128) NOT NULL COMMENT '触发登录的客户端标识',
    provider_code VARCHAR(64) NULL COMMENT '经第三方联邦登录时的提供方编码',
    sid VARCHAR(128) NULL COMMENT 'Keycloak 会话 ID；用于单点登出，非 JWT 契约声明',
    id_token_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL COMMENT 'id_token 的 HMAC 摘要，仅用于登出对账，禁止存原始令牌',
    device_label VARCHAR(128) NULL COMMENT '设备或终端标签',
    trace_id VARCHAR(64) NULL COMMENT '追踪 ID，仅用于观测',
    login_at DATETIME(3) NOT NULL COMMENT '登录时刻，UTC',
    expires_at DATETIME(3) NOT NULL COMMENT '会话到期时刻，UTC',
    logout_at DATETIME(3) NULL COMMENT '登出时刻，UTC',
    logout_reason VARCHAR(32) NULL COMMENT '登出原因：USER_LOGOUT/SSO_LOGOUT/ADMIN_FORCE/EXPIRED',
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE' COMMENT '会话状态：ACTIVE/LOGGED_OUT/EXPIRED',
    creator_id BIGINT NOT NULL COMMENT '创建人 ID',
    creator_name VARCHAR(64) NOT NULL COMMENT '创建人姓名快照',
    create_time DATETIME(3) NOT NULL COMMENT '创建时间，UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sso_session_tenant_id (tenant_id, id),
    KEY idx_sso_session_sid (tenant_id, sid, status),
    KEY idx_sso_session_account (tenant_id, account_id, status),
    KEY idx_sso_session_expiry (tenant_id, status, expires_at),
    CONSTRAINT fk_sso_session_account FOREIGN KEY (tenant_id, account_id)
        REFERENCES iam_account (tenant_id, id)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_sso_session_issuer FOREIGN KEY (issuer_code)
        REFERENCES iam_idp_issuer (code)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT fk_sso_session_provider FOREIGN KEY (provider_code)
        REFERENCES iam_sso_provider (code)
        ON DELETE RESTRICT ON UPDATE RESTRICT,
    CONSTRAINT chk_sso_session_period CHECK (expires_at > login_at),
    CONSTRAINT chk_sso_session_status CHECK (status IN ('ACTIVE', 'LOGGED_OUT', 'EXPIRED')),
    CONSTRAINT chk_sso_session_logout CHECK (
        (status = 'ACTIVE' AND logout_at IS NULL AND logout_reason IS NULL)
        OR (status <> 'ACTIVE' AND logout_at IS NOT NULL AND logout_reason IS NOT NULL)
    ),
    CONSTRAINT chk_sso_session_logout_reason CHECK (
        logout_reason IS NULL
        OR logout_reason IN ('USER_LOGOUT', 'SSO_LOGOUT', 'ADMIN_FORCE', 'EXPIRED')
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM SSO 会话与单点登出追踪';

-- ============================================================================
-- 五、租户级表：审计
-- ============================================================================

CREATE TABLE iam_audit_log (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id BIGINT NOT NULL COMMENT '租户 ID',
    event_type VARCHAR(64) NOT NULL COMMENT '事件类型：LOGIN_SUCCESS/LOGIN_FAILURE/LOGOUT/SSO_LOGIN_SUCCESS/SSO_LOGIN_FAILURE/SSO_LOGOUT/ACCOUNT_LINK/ACCOUNT_UNLINK/PASSWORD_CHANGE/PASSWORD_RESET/PASSWORD_FORCE_CHANGE_REQUIRED/PERMISSION_CHANGE/DATA_PERMISSION_DENIED/CROSS_TENANT_ACCESS',
    principal_type VARCHAR(16) NOT NULL COMMENT '主体类型：USER/CLIENT/SYSTEM',
    account_id BIGINT NULL COMMENT '账号 ID；client/system 主体为空',
    subject VARCHAR(255) NULL COMMENT '令牌 sub 或主体标识',
    client_id VARCHAR(128) NULL COMMENT '令牌所属客户端标识',
    trace_id VARCHAR(64) NULL COMMENT '追踪 ID，仅用于观测',
    result VARCHAR(16) NOT NULL COMMENT '结果：SUCCESS/FAILURE/DENIED',
    detail JSON NULL COMMENT '受控摘要，禁止记录令牌、密码与敏感载荷',
    occurred_at DATETIME(6) NOT NULL COMMENT '事件发生时刻，UTC',
    created_at DATETIME(6) NOT NULL COMMENT '审计落库时刻，UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_audit_tenant_id (tenant_id, id),
    KEY idx_audit_tenant_time (tenant_id, occurred_at, id),
    KEY idx_audit_account (tenant_id, account_id, occurred_at),
    KEY idx_audit_event (tenant_id, event_type, occurred_at),
    CONSTRAINT chk_audit_principal CHECK (principal_type IN ('USER', 'CLIENT', 'SYSTEM')),
    CONSTRAINT chk_audit_result CHECK (result IN ('SUCCESS', 'FAILURE', 'DENIED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 认证与授权审计日志';
