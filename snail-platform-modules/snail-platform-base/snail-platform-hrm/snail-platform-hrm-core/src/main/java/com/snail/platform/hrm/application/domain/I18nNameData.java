package com.snail.platform.hrm.application.domain;

/**
 * 应用层多语言名称数据。
 */
public class I18nNameData extends AuditableData {

    /** 资源类型编码。 */
    private String resourceType;
    /** 资源 ID。 */
    private Long resourceId;
    /** 语言标签。 */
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
