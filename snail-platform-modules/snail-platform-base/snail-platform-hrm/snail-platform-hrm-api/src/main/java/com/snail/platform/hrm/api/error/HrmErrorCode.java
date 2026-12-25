package com.snail.platform.hrm.api.error;

import com.snail.platform.framework.core.error.ErrorCode;

/**
 * HRM 稳定错误码契约；消息键与错误码一致，文案由 i18n/hrm/messages 资源按 Locale 解析。
 */
public enum HrmErrorCode implements ErrorCode {

    /** 请求参数格式、长度、必填或枚举值非法。 */
    REQUEST_INVALID("hrm.request.invalid", 400),
    /** 语言标签非法或不在受支持列表。 */
    LOCALE_UNSUPPORTED("hrm.locale.unsupported", 400),
    /** 父组织不存在或已停用。 */
    ORGANIZATION_PARENT_DISABLED("hrm.organization.parent-disabled", 409),
    /** 组织编码租户内重复。 */
    ORGANIZATION_CODE_EXISTS("hrm.organization.code-exists", 409),
    /** 组织不存在或跨租户不可见。 */
    ORGANIZATION_NOT_FOUND("hrm.organization.not-found", 404),
    /** 组织移动目标为自身或后代。 */
    ORGANIZATION_CYCLE("hrm.organization.cycle", 409),
    /** 组织停用时仍存在启用的子组织、岗位、有效任职或法人雇佣。 */
    ORGANIZATION_HAS_REFERENCES("hrm.organization.has-references", 409),
    /** 岗位不存在。 */
    POSITION_NOT_FOUND("hrm.position.not-found", 404),
    /** 岗位编码租户内重复。 */
    POSITION_CODE_EXISTS("hrm.position.code-exists", 409),
    /** 停用岗位时仍被有效任职引用。 */
    POSITION_HAS_REFERENCES("hrm.position.has-references", 409),
    /** 岗位所属组织不合法或与任职组织不一致。 */
    POSITION_ORG_MISMATCH("hrm.position.org-mismatch", 400),
    /** 员工不存在。 */
    EMPLOYEE_NOT_FOUND("hrm.employee.not-found", 404),
    /** 首次入职工号已存在。 */
    EMPLOYEE_NO_EXISTS("hrm.employee.employee-no-exists", 409),
    /** 员工当前不满足再次入职条件。 */
    EMPLOYEE_NOT_REHIRABLE("hrm.employee.not-rehirable", 409),
    /** 当前有效雇佣不存在。 */
    EMPLOYMENT_NOT_FOUND("hrm.employment.not-found", 409),
    /** 雇佣状态不允许当前异动。 */
    EMPLOYMENT_INVALID_STATE("hrm.employment.invalid-state", 409),
    /** 任职不存在；当前主任职缺失时可由调用方覆盖为 409。 */
    ASSIGNMENT_NOT_FOUND("hrm.assignment.not-found", 404),
    /** 汇报经理任职已关闭、过期或员工无效。 */
    ASSIGNMENT_MANAGER_INVALID("hrm.assignment.manager-invalid", 409),
    /** 汇报关系形成自指或任意长度环。 */
    ASSIGNMENT_MANAGER_CYCLE("hrm.assignment.manager-cycle", 409),
    /** 关闭任职时仍存在未关闭下属引用。 */
    ASSIGNMENT_HAS_REPORTEES("hrm.assignment.has-reportees", 409),
    /** 生效日期不合法或日期区间非法。 */
    CHANGE_INVALID_DATE("hrm.change.invalid-date", 400),
    /** 前置状态或业务规则不允许当前异动。 */
    CHANGE_NOT_ALLOWED("hrm.change.not-allowed", 409),
    /** 同一员工同一生效区间已存在其他成功异动。 */
    CHANGE_SAME_DAY_CONFLICT("hrm.change.same-day-conflict", 409),
    /** 相同幂等键被用于不同员工、类型、日期或业务目标。 */
    CHANGE_IDEMPOTENCY_CONFLICT("hrm.change.idempotency-conflict", 409),
    /** 证件类型与证件号未成对提供或证件类型不合法。 */
    PROFILE_ID_TYPE_REQUIRED("hrm.profile.id-type-required", 400),
    /** 敏感资料档案不存在。 */
    PROFILE_NOT_FOUND("hrm.profile.not-found", 404),
    /** 乐观锁版本冲突或可重试并发冲突。 */
    PERSISTENCE_CONCURRENT_CONFLICT("hrm.persistence.concurrent-conflict", 409),
    /** 加密组件或密钥不可用。 */
    CRYPTO_UNAVAILABLE("hrm.crypto.unavailable", 503);

    private final String code;
    private final int httpStatus;

    HrmErrorCode(String code, int httpStatus) {
        this.code = code;
        this.httpStatus = httpStatus;
    }

    /**
     * 返回稳定错误码，同时作为消息资源 key。
     *
     * @return 错误码
     */
    @Override
    public String code() {
        return code;
    }

    /**
     * 返回国际化消息 key，与错误码保持一致。
     *
     * @return 消息 key
     */
    @Override
    public String messageKey() {
        return code;
    }

    /**
     * 返回默认 HTTP 状态码。
     *
     * @return HTTP 状态码
     */
    @Override
    public int defaultHttpStatus() {
        return httpStatus;
    }
}
