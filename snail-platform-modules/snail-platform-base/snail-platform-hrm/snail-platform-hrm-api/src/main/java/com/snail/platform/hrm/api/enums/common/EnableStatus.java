package com.snail.platform.hrm.api.enums.common;

/**
 * 组织、岗位启停用状态稳定编码。
 */
public enum EnableStatus {

    /** 启用。 */
    ENABLED,
    /** 停用。 */
    DISABLED;

    /**
     * 返回持久化与校验使用的稳定编码。
     *
     * @return 枚举名编码
     */
    public String code() {
        return name();
    }
}
