package com.snail.platform.iam.api.enums;

/**
 * 账号类型；决定账号的创建来源与可用登录方式。
 */
public enum AccountType {

    /** 内部员工账号，由管理员手工开户或 HRM 入职事件触发。 */
    INTERNAL,
    /** 供应商 / 客户协同账号。 */
    EXTERNAL,
    /** 服务账号，供系统集成使用，不对应自然人。 */
    SERVICE
}
