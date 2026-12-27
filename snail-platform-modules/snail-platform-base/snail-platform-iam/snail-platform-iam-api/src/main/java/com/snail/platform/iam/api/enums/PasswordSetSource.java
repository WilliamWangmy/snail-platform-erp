package com.snail.platform.iam.api.enums;

/**
 * 当前密码的设置来源；用于审计追溯与策略判定（首次初始密码不参与历史防复用起点）。
 */
public enum PasswordSetSource {

    /** 开户时的初始密码。 */
    INITIAL,
    /** 管理员重置产生。 */
    ADMIN_RESET,
    /** 用户自行修改产生。 */
    USER
}
