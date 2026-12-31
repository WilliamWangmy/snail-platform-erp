package com.snail.platform.iam.domain.model;

/**
 * 角色领域数据。
 */
public class RoleData extends AuditableData {

    private String code;
    private String name;
    private String dataScopeDefault;
    private String status;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDataScopeDefault() { return dataScopeDefault; }
    public void setDataScopeDefault(String dataScopeDefault) { this.dataScopeDefault = dataScopeDefault; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
