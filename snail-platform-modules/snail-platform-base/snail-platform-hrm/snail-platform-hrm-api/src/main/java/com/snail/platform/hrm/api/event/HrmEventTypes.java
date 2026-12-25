package com.snail.platform.hrm.api.event;

/**
 * HRM 事件类型常量；事件名与版本一经发布不可改名或改变语义。
 */
public final class HrmEventTypes {

    /** 组织新建成功。 */
    public static final String ORGANIZATION_CREATED = "snail.hrm.organization.created.v1";
    /** 组织名称、排序、层级或状态变更成功。 */
    public static final String ORGANIZATION_UPDATED = "snail.hrm.organization.updated.v1";
    /** 岗位新建成功。 */
    public static final String POSITION_CREATED = "snail.hrm.position.created.v1";
    /** 岗位名称、排序或状态变更成功。 */
    public static final String POSITION_UPDATED = "snail.hrm.position.updated.v1";
    /** 员工规范姓名维护成功。 */
    public static final String EMPLOYEE_UPDATED = "snail.hrm.employee.updated.v1";
    /** 首次入职成功。 */
    public static final String EMPLOYEE_ONBOARDED = "snail.hrm.employee.onboarded.v1";
    /** 再次入职成功。 */
    public static final String EMPLOYEE_REHIRED = "snail.hrm.employee.rehired.v1";
    /** 试用转正成功。 */
    public static final String EMPLOYEE_REGULARIZED = "snail.hrm.employee.regularized.v1";
    /** 同法人或跨法人调动成功。 */
    public static final String EMPLOYEE_TRANSFERRED = "snail.hrm.employee.transferred.v1";
    /** 离职成功。 */
    public static final String EMPLOYEE_OFFBOARDED = "snail.hrm.employee.offboarded.v1";

    /** 常量类禁止实例化。 */
    private HrmEventTypes() {
    }
}
