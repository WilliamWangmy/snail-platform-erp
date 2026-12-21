-- 通用支撑服务初始迁移：创建单据编号序列表。
-- 表归属 snail_erp_common Schema（由 Flyway schemas/create-schemas 机制保证存在）。
CREATE TABLE number_sequence (
    biz_key       VARCHAR(64) NOT NULL COMMENT '业务键，区分单据类型',
    current_value BIGINT      NOT NULL COMMENT '当前已发出的最大序号',
    PRIMARY KEY (biz_key)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '单据编号序列表';
