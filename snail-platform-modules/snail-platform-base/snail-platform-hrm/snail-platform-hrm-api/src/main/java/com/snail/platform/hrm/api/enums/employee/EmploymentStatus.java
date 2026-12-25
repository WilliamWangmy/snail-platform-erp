package com.snail.platform.hrm.api.enums.employee;

/**
 * 雇佣状态稳定编码；进行状态迁移转换时不可跳回已结束状态。
 */
public enum EmploymentStatus {

    /** 试用。 */
    PROBATION,
    /** 在职。 */
    ACTIVE,
    /** 离职。 */
    LEFT;

    /**
     * 返回持久化与校验使用的稳定编码。
     *
     * @return 枚举名编码
     */
    public String code() {
        return name();
    }
}
