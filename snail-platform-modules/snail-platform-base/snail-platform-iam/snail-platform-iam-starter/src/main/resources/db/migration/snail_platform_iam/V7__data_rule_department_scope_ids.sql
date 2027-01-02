-- V7：数据权限规则 scope_ids 约束对齐 DataScopeResolver 契约。
-- 原约束只允许 ORGANIZATIONS/CUSTOMERS 携带 scope_ids，但裁决器对 DEPARTMENT / DEPARTMENT_WITH_CHILDREN
-- 从 scope_ids 首元素取部门 ID，导致部门类规则无法配置出可命中的范围。
-- 本迁移放开：部门类允许 NULL（保留未来按账号部门动态解析）或恰好一个元素的正整数数组；
-- 集合类（ORGANIZATIONS/CUSTOMERS）维持必填数组；ALL/SELF 维持必须为 NULL。

ALTER TABLE iam_data_permission_rule DROP CHECK chk_data_rule_scope_ids;

ALTER TABLE iam_data_permission_rule ADD CONSTRAINT chk_data_rule_scope_ids CHECK (
    (scope_type IN ('ORGANIZATIONS', 'CUSTOMERS') AND scope_ids IS NOT NULL)
    OR (scope_type IN ('DEPARTMENT', 'DEPARTMENT_WITH_CHILDREN')
        AND (scope_ids IS NULL OR JSON_LENGTH(scope_ids) = 1))
    OR (scope_type IN ('ALL', 'SELF') AND scope_ids IS NULL)
);
