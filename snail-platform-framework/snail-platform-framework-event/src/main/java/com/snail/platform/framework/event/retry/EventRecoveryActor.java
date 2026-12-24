package com.snail.platform.framework.event.retry;

/**
 * 经授权确认的死信治理操作者。
 *
 * @param id 正数操作者标识
 * @param displayName 去除首尾空白后的非空显示名
 */
public record EventRecoveryActor(long id, String displayName) {

    /**
     * 校验审计所需的操作者字段。
     */
    public EventRecoveryActor {
        if (id <= 0) {
            throw new IllegalArgumentException("event recovery actor id must be positive");
        }
        if (displayName == null || displayName.isBlank() || displayName.length() > 64) {
            throw new IllegalArgumentException("event recovery actor displayName must be non-blank and at most 64 characters");
        }
        displayName = displayName.strip();
    }
}
