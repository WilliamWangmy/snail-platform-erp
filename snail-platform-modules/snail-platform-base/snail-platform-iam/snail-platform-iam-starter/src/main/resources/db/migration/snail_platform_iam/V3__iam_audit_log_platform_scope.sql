-- V3__iam_audit_log_platform_scope.sql
-- V0.2 评审修订：放开 iam_audit_log.tenant_id 非空约束，支持平台级动作审计
-- 平台级动作（iam_client / iam_permission / iam_idp_issuer / iam_sso_provider 等平台表管理变更）无租户上下文，tenant_id 记 NULL；
-- 租户级动作 tenant_id 必填，由服务层显式写入；审计表加入 snail.data.tenant.platform-tables 白名单退出租户拦截器。

ALTER TABLE iam_audit_log
    MODIFY COLUMN tenant_id BIGINT NULL COMMENT '租户 ID；平台级动作（客户端/权限码/发行方/提供方管理等）为 NULL，租户级动作由服务层显式写入';

-- 平台级审计检索（tenant_id IS NULL）：按事件类型 + 时间
ALTER TABLE iam_audit_log
    ADD KEY idx_audit_platform_time (event_type, occurred_at);
