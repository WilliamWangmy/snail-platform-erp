package com.snail.platform.framework.event;

/**
 * 事件的数据适用范围。
 */
public enum EventScope {

    /** 全局事件，必须不携带租户。 */
    GLOBAL,

    /** 租户事件，必须携带正整数租户标识。 */
    TENANT
}
