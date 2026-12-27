package com.snail.platform.iam.api.enums;

/**
 * 账号生命周期状态；与 iam_account.status CHECK 约束保持一致。
 *
 * <p>DISABLED/LOCKED 状态不得签发新令牌，已有令牌由令牌有效期与
 * Keycloak 会话撤销共同收敛（详细设计 §4.1）。</p>
 */
public enum AccountStatus {

    /** 待激活：已建档但未完成首次登录改密。 */
    PENDING_ACTIVATION,
    /** 正常可用。 */
    ACTIVE,
    /** 已停用：管理员显式停用或离职事件触发冻结。 */
    DISABLED,
    /** 锁定：连续认证失败达到阈值后的临时锁定。 */
    LOCKED
}
