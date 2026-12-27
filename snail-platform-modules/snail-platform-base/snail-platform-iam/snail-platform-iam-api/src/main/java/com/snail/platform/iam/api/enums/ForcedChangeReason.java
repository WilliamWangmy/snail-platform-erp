package com.snail.platform.iam.api.enums;

/**
 * 强制改密原因；与 must_change_password 严格成对（CHECK 约束保证），must_change_password=0 时必须为空。
 */
public enum ForcedChangeReason {

    /** 首次激活 / 入职开户。 */
    FIRST_LOGIN,
    /** 管理员重置密码。 */
    ADMIN_RESET,
    /** 登录时发现密码已过策略有效期。 */
    POLICY_EXPIRED,
    /** 疑似泄露 / 安全事件。 */
    COMPROMISED
}
