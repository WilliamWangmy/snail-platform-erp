-- 账号密码登录（平台自签令牌）：签发密钥表 + 租户本地登录开关（详细设计 §3）
-- iam_token_key 为平台级表，无租户列，需加入 snail.data.tenant.platform-tables 白名单
CREATE TABLE iam_token_key (
    id                  BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
    kid                 VARCHAR(64)     NOT NULL COMMENT '密钥 ID，platform-{key_version}',
    key_version         INT UNSIGNED    NOT NULL COMMENT '密钥版本，单调递增',
    algorithm           VARCHAR(16)     NOT NULL DEFAULT 'RS256' COMMENT '签名算法',
    key_bits            INT UNSIGNED    NOT NULL DEFAULT 2048 COMMENT '密钥位数',
    private_cipher      VARBINARY(4096) NULL COMMENT '信封加密私钥（PKCS#8 PEM）；source=CONFIG 时为 NULL',
    private_key_version INT UNSIGNED    NULL COMMENT '信封密钥版本；source=CONFIG 时为 NULL',
    public_jwk          JSON            NOT NULL COMMENT '公钥 JWK（kty/n/e/kid），JWKS 端点直接输出',
    source              VARCHAR(16)     NOT NULL COMMENT 'AUTO_GENERATED=自动生成落库 / CONFIG=配置注入不落库',
    status              VARCHAR(16)     NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE=签发中 / RETIRED=已退役',
    activated_at        DATETIME(3)     NOT NULL COMMENT '启用时刻，UTC',
    retired_at          DATETIME(3)     NULL COMMENT '退役时刻，宽限期计算基准，UTC',
    creator_id          BIGINT          NOT NULL DEFAULT 0 COMMENT '创建人 ID',
    creator_name        VARCHAR(64)     NOT NULL DEFAULT '' COMMENT '创建人显示名',
    create_time         DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间，UTC',
    updater_id          BIGINT          NOT NULL DEFAULT 0 COMMENT '更新人 ID',
    update_time         DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间，UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_token_key_kid (kid),
    UNIQUE KEY uk_token_key_version (key_version),
    KEY idx_token_key_status_activated (status, activated_at),
    CONSTRAINT chk_token_key_status CHECK (status IN ('ACTIVE', 'RETIRED')),
    CONSTRAINT chk_token_key_source CHECK (source IN ('AUTO_GENERATED', 'CONFIG'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='平台登录令牌签发密钥';

ALTER TABLE iam_tenant
    ADD COLUMN local_login_enabled TINYINT(1) NOT NULL DEFAULT 1 COMMENT '是否允许账号密码本地登录' AFTER status;
