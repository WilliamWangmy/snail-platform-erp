package com.snail.platform.hrm.api.enums.employee;

/**
 * 雇佣类型稳定编码。
 */
public enum EmploymentType {

    /** 全职。 */
    FULL_TIME,
    /** 兼职。 */
    PART_TIME,
    /** 实习。 */
    INTERN,
    /** 劳务派遣。 */
    LABOR_DISPATCH;

    /**
     * 返回持久化与校验使用的稳定编码。
     *
     * @return 枚举名编码
     */
    public String code() {
        return name();
    }
}
