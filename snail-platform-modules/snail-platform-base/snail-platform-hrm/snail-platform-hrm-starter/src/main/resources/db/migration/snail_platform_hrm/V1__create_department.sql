-- 组织人事系统初始迁移：创建部门表。
-- 表归属 snail_platform_hrm Schema（由 Flyway schemas/create-schemas 机制保证存在）。
CREATE TABLE department (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    code        VARCHAR(64)  NOT NULL                COMMENT '部门编码，全局唯一',
    name        VARCHAR(128) NOT NULL                COMMENT '部门名称',
    parent_code VARCHAR(64)  NULL                    COMMENT '上级部门编码，顶级部门为空',
    PRIMARY KEY (id),
    CONSTRAINT uk_department_code UNIQUE (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '部门表';
