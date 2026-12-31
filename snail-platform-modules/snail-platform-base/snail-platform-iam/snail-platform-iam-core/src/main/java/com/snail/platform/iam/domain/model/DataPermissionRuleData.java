package com.snail.platform.iam.domain.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 数据权限规则领域数据；scopeIds 以 JSON 数组文本保存，并提供与 PO 一致的解析/序列化语义。
 */
public class DataPermissionRuleData extends AuditableData {

    private String principalType;
    private Long principalId;
    private String domain;
    private String resourceType;
    private String scopeType;
    private String scopeIds;
    private Integer priority;
    private String status;

    public String getPrincipalType() { return principalType; }
    public void setPrincipalType(String principalType) { this.principalType = principalType; }
    public Long getPrincipalId() { return principalId; }
    public void setPrincipalId(Long principalId) { this.principalId = principalId; }
    public String getDomain() { return domain; }
    public void setDomain(String domain) { this.domain = domain; }
    public String getResourceType() { return resourceType; }
    public void setResourceType(String resourceType) { this.resourceType = resourceType; }
    public String getScopeType() { return scopeType; }
    public void setScopeType(String scopeType) { this.scopeType = scopeType; }
    public String getScopeIds() { return scopeIds; }
    public void setScopeIds(String scopeIds) { this.scopeIds = scopeIds; }
    public Integer getPriority() { return priority; }
    public void setPriority(Integer priority) { this.priority = priority; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    /**
     * 将 scopeIds JSON 文本解析为 Long 列表；空或非法返回 null。
     *
     * @return ID 列表；无配置或非法时返回 null
     */
    public List<Long> getScopeIdsAsList() {
        if (scopeIds == null || scopeIds.isBlank()) {
            return null;
        }
        try {
            List<Long> ids = new ArrayList<>();
            com.fasterxml.jackson.databind.JsonNode node =
                    new com.fasterxml.jackson.databind.ObjectMapper().readTree(scopeIds);
            if (!node.isArray()) {
                return null;
            }
            node.forEach(n -> ids.add(n.asLong()));
            return ids;
        } catch (Exception ex) {
            return null;
        }
    }

    /**
     * 将 ID 列表序列化为 scopeIds JSON 文本。
     *
     * @param ids ID 列表，可为空
     */
    public void setScopeIdsFromList(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            this.scopeIds = null;
            return;
        }
        try {
            this.scopeIds = new com.fasterxml.jackson.databind.ObjectMapper()
                    .writeValueAsString(new ArrayList<>(ids));
        } catch (Exception ex) {
            this.scopeIds = null;
        }
    }
}
