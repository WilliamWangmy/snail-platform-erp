package com.snail.platform.iam.api.enums;

/**
 * 数据权限范围类型；与角色 data_scope_default、规则 scope_type 及
 * framework-security {@code DataPermissionScope} 的 6 种记录一一对应（详细设计 §4.6）。
 */
public enum DataScopeType {

    /** 全部数据（仅限当前租户内）。 */
    ALL,
    /** 仅本人数据。 */
    SELF,
    /** 本部门数据。 */
    DEPARTMENT,
    /** 本部门及子部门数据：依赖 iam_org_snapshot.materialized_path 计算子树。 */
    DEPARTMENT_WITH_CHILDREN,
    /** 指定组织集合：scope_ids 必填且为去重正整数数组。 */
    ORGANIZATIONS,
    /** 指定客户集合：scope_ids 必填且为去重正整数数组。 */
    CUSTOMERS
}
