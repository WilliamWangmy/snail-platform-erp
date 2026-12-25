package com.snail.platform.hrm.api.enums.change;

/**
 * 已生效异动类型稳定编码。
 */
public enum ChangeType {

    /** 首次入职或再次入职。 */
    ONBOARD,
    /** 转正。 */
    REGULARIZE,
    /** 同法人或跨法人调动。 */
    TRANSFER,
    /** 离职。 */
    OFFBOARD;

    /**
     * 返回持久化与校验使用的稳定编码。
     *
     * @return 枚举名编码
     */
    public String code() {
        return name();
    }
}
