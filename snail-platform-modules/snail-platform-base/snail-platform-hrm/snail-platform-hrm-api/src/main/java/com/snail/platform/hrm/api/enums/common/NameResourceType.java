package com.snail.platform.hrm.api.enums.common;

/**
 * 多语言名称归属资源类型。
 */
public enum NameResourceType {

    /** 组织。 */
    ORGANIZATION,
    /** 岗位。 */
    POSITION;

    /**
     * 返回持久化与校验使用的稳定编码。
     *
     * @return 枚举名编码
     */
    public String code() {
        return name();
    }
}
