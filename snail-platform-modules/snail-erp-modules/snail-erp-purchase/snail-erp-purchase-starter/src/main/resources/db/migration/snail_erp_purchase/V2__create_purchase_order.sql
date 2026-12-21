-- 采购管理系统初始迁移：创建采购单表。
-- 表归属 snail_erp_purchase Schema（由 Flyway schemas/create-schemas 机制保证存在）。
-- 版本号从 V2 起：与 common 模块的迁移共存于同一 Flyway 运行时避免版本冲突（各模块版本段互不重叠）。
CREATE TABLE purchase_order (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    code          VARCHAR(64)  NOT NULL                COMMENT '单据编号，由通用支撑服务生成',
    supplier_name VARCHAR(128) NOT NULL                COMMENT '供应商名称',
    remark        VARCHAR(512) NULL                    COMMENT '备注说明',
    status        VARCHAR(32)  NOT NULL                COMMENT '单据状态：DRAFT/SUBMITTED',
    PRIMARY KEY (id),
    CONSTRAINT uk_purchase_order_code UNIQUE (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '采购单表';
