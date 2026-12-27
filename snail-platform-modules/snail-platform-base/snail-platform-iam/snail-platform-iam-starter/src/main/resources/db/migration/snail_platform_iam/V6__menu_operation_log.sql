-- 菜单管理与操作日志（详细设计 §3）：菜单主档（平台级）+ 角色-菜单授权（租户级）
-- iam_menu 为平台级表，无租户列，需加入 snail.data.tenant.platform-tables 白名单
CREATE TABLE iam_menu (
    id              BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    code            VARCHAR(64) NOT NULL COMMENT '菜单编码，平台内唯一，创建后不可变',
    parent_id       BIGINT NULL COMMENT '父菜单 ID；根节点为 NULL',
    name            VARCHAR(128) NOT NULL COMMENT '菜单显示名',
    menu_type       VARCHAR(16) NOT NULL COMMENT '类型：DIRECTORY 目录/MENU 页面/BUTTON 按钮',
    path            VARCHAR(255) NULL COMMENT '前端路由路径；DIRECTORY/MENU 必填，BUTTON 为空',
    component       VARCHAR(255) NULL COMMENT '前端组件标识；MENU 必填，其余为空',
    icon            VARCHAR(64) NULL COMMENT '图标标识，可空',
    permission_code VARCHAR(128) NULL COMMENT '绑定的权限码；DIRECTORY 为空，MENU/BUTTON 必填',
    sort_order      INT NOT NULL DEFAULT 0 COMMENT '同级排序号，升序',
    visible         TINYINT NOT NULL DEFAULT 1 COMMENT '是否在菜单栏可见：1 是/0 隐藏路由',
    status          VARCHAR(16) NOT NULL DEFAULT 'ENABLED' COMMENT '状态：ENABLED/DISABLED',
    creator_id      BIGINT NOT NULL DEFAULT 0 COMMENT '创建人 ID',
    creator_name    VARCHAR(64) NOT NULL DEFAULT '' COMMENT '创建人姓名快照',
    create_time     DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间，UTC',
    updater_id      BIGINT NOT NULL DEFAULT 0 COMMENT '更新人 ID',
    update_time     DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间，UTC',
    deleted         TINYINT NOT NULL DEFAULT 0 COMMENT '逻辑删除标记',
    version         INT NOT NULL DEFAULT 0 COMMENT '乐观锁版本号',
    PRIMARY KEY (id),
    UNIQUE KEY uk_menu_code (code),
    KEY idx_menu_parent (parent_id, sort_order),
    CONSTRAINT chk_menu_type CHECK (menu_type IN ('DIRECTORY', 'MENU', 'BUTTON')),
    CONSTRAINT chk_menu_status CHECK (status IN ('ENABLED', 'DISABLED')),
    CONSTRAINT chk_menu_visible CHECK (visible IN (0, 1)),
    CONSTRAINT chk_menu_deleted CHECK (deleted IN (0, 1)),
    CONSTRAINT chk_menu_version CHECK (version >= 0)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 菜单主档（平台级）';

CREATE TABLE iam_role_menu (
    id         BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键 ID',
    tenant_id  BIGINT NOT NULL COMMENT '租户 ID',
    role_id    BIGINT NOT NULL COMMENT '角色 ID（iam_role）',
    menu_id    BIGINT NOT NULL COMMENT '菜单 ID（iam_menu）',
    granter_id BIGINT NOT NULL DEFAULT 0 COMMENT '授权人账号 ID',
    grant_time DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '授权时间，UTC',
    PRIMARY KEY (id),
    UNIQUE KEY uk_role_menu (tenant_id, role_id, menu_id),
    KEY idx_role_menu_menu (tenant_id, menu_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='IAM 角色-菜单授权';
