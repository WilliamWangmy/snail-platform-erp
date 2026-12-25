package com.snail.platform.hrm.domain.employee;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.hrm.api.enums.employee.EmploymentStatus;
import com.snail.platform.hrm.api.error.HrmErrorCode;
import java.time.LocalDate;

/**
 * 雇佣状态与日期规则：入职初始状态、试用期日期、转正/调动/离职前置状态。
 */
public final class EmploymentPolicy {

    /** 工具类禁止实例化。 */
    private EmploymentPolicy() {
    }

    /**
     * 推导入职初始状态：提供试用结束日则为 PROBATION，否则为 ACTIVE。
     *
     * @param probationEndDate 计划试用期结束日，可空
     * @return 初始雇佣状态
     */
    public static EmploymentStatus initialStatus(LocalDate probationEndDate) {
        return probationEndDate == null ? EmploymentStatus.ACTIVE : EmploymentStatus.PROBATION;
    }

    /**
     * 校验计划试用期结束日必须严格晚于入职日。
     *
     * @param effectiveDate 入职/异动生效日
     * @param probationEndDate 计划试用期结束日，可空
     */
    public static void validateProbationEndDate(LocalDate effectiveDate, LocalDate probationEndDate) {
        if (probationEndDate != null && !probationEndDate.isAfter(effectiveDate)) {
            throw new BizException(HrmErrorCode.CHANGE_INVALID_DATE);
        }
    }

    /**
     * 判断是否允许转正：仅试用期可转正。
     *
     * @param status 当前雇佣状态
     * @return 可转正返回 true
     */
    public static boolean canRegularize(EmploymentStatus status) {
        return status == EmploymentStatus.PROBATION;
    }

    /**
     * 判断是否允许调动：仅 ACTIVE 状态可调动。
     *
     * @param status 当前雇佣状态
     * @return 可调动返回 true
     */
    public static boolean canTransfer(EmploymentStatus status) {
        return status == EmploymentStatus.ACTIVE;
    }

    /**
     * 判断是否允许离职：试用或在职均可办理离职。
     *
     * @param status 当前雇佣状态
     * @return 可离职返回 true
     */
    public static boolean canOffboard(EmploymentStatus status) {
        return status == EmploymentStatus.PROBATION || status == EmploymentStatus.ACTIVE;
    }
}
