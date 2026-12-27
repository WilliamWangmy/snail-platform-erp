package com.snail.platform.iam.api.enums;

/**
 * SSO 会话状态；ACTIVE 与终态互斥，终态必须携带 logout_at 与 logout_reason（CHECK 约束保证）。
 */
public enum SsoSessionStatus {

    /** 会话有效。 */
    ACTIVE,
    /** 用户主动登出。 */
    LOGGED_OUT,
    /** 单点登出广播触发。 */
    SSO_LOGOUT,
    /** 管理员强制下线。 */
    ADMIN_FORCE,
    /** 自然过期。 */
    EXPIRED
}
