package com.snail.platform.hrm.api.enums.organization;

/**
 * 组织类型稳定编码；展示文案由消息资源按 Locale 解析，不随接口存储或传输中文。
 */
public enum OrganizationType {

    /** 集团。 */
    GROUP,
    /** 法人。 */
    LEGAL_ENTITY,
    /** 公司。 */
    COMPANY,
    /** 工厂。 */
    FACTORY,
    /** 部门。 */
    DEPARTMENT;

    /**
     * 返回持久化与校验使用的稳定编码。
     *
     * @return 枚举名编码
     */
    public String code() {
        return name();
    }
}
