package com.snail.platform.framework.data.audit;

/**
 * 经认证域或受控任务提供的可信审计主体。
 *
 * @param id 操作者 ID，必须为正数
 * @param displayName 操作者显示名，去除首尾空白后非空且不超过 64 字符
 */
public record AuditActor(long id, String displayName) {

    /**
     * 校验并规整审计主体：id 必须为正数，显示名去除首尾空白后非空且不超过 64 字符。
     *
     * @throws IllegalArgumentException id 非正数或显示名不合规
     */
    public AuditActor {
        // 审计主体 ID 必须为正数
        if (id <= 0) {
            throw new IllegalArgumentException("audit actor id must be positive");
        }
        // 显示名不得为 null、空串或仅含空白
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("audit actor display name must not be blank");
        }
        // 保存前去除首尾空白
        displayName = displayName.trim();
        // trim 后的显示名最长 64 字符
        if (displayName.length() > 64) {
            throw new IllegalArgumentException("audit actor display name must not exceed 64 characters");
        }
    }
}
