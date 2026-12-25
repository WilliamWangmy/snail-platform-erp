package com.snail.platform.hrm.infrastructure.persistence.po.common;

import com.baomidou.mybatisplus.annotation.TableName;

/**
 * 组织/岗位多语言名称持久化对象，对应 hrm_i18n_name。
 */
@TableName("hrm_i18n_name")
public class I18nNamePo extends AuditablePo {

    /** 资源类型：ORGANIZATION 或 POSITION。 */
    private String resourceType;

    /** 对应组织或岗位主键的多态引用。 */
    private Long resourceId;

    /** 规范化 BCP 47 语言标签。 */
    private String locale;

    /** 该语言下的官方名称。 */
    private String name;

    public String getResourceType() {
        return resourceType;
    }

    public void setResourceType(String resourceType) {
        this.resourceType = resourceType;
    }

    public Long getResourceId() {
        return resourceId;
    }

    public void setResourceId(Long resourceId) {
        this.resourceId = resourceId;
    }

    public String getLocale() {
        return locale;
    }

    public void setLocale(String locale) {
        this.locale = locale;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
