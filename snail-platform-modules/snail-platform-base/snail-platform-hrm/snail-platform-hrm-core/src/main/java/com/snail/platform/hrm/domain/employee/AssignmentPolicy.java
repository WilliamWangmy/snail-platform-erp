package com.snail.platform.hrm.domain.employee;

import java.time.LocalDate;

/**
 * 有效期与汇报关系规则：所有日期区间按半开区间 [from,to) 判断。
 */
public final class AssignmentPolicy {

    /** 工具类禁止实例化。 */
    private AssignmentPolicy() {
    }

    /**
     * 判断有效期 [from,to) 是否覆盖指定日期；to 为空表示尚未关闭。
     *
     * @param from 生效日（含）
     * @param to 终止日（不含），可为空
     * @param date 查询日
     * @return 覆盖该日返回 true
     */
    public static boolean isEffective(LocalDate from, LocalDate to, LocalDate date) {
        if (from == null || date == null) {
            return false;
        }
        return !date.isBefore(from) && (to == null || date.isBefore(to));
    }

    /**
     * 判断两个半开区间是否重叠；空终止日表示延伸到无穷。
     *
     * @param aFrom 区间 A 开始日
     * @param aTo 区间 A 结束日，可为空
     * @param bFrom 区间 B 开始日
     * @param bTo 区间 B 结束日，可为空
     * @return 存在交集返回 true
     */
    public static boolean overlaps(LocalDate aFrom, LocalDate aTo, LocalDate bFrom, LocalDate bTo) {
        return (bTo == null || aFrom.isBefore(bTo)) && (aTo == null || bFrom.isBefore(aTo));
    }
}
