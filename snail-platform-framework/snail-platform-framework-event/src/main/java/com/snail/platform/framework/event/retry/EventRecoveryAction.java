package com.snail.platform.framework.event.retry;

/**
 * 受权死信治理操作。
 */
public enum EventRecoveryAction {
    /** 将 DEAD 投递重新排队。 */
    REQUEUE,
    /** 将 DEAD 投递标记为不再处理。 */
    SKIP
}
