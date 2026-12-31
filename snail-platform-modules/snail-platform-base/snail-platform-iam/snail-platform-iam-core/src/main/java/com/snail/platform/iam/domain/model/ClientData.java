package com.snail.platform.iam.domain.model;

import java.time.Instant;
import java.util.List;

/**
 * OAuth 客户端领域数据，提供与持久化对象一致的 URI 列表解析能力。
 */
public class ClientData {

    private Long id;
    private String clientId;
    private String issuerCode;
    private String name;
    private String redirectUris;
    private String postLogoutRedirectUris;
    private Integer pkceRequired;
    private String allowedGrantTypes;
    private String defaultAudiences;
    private String status;
    private Instant createTime;
    private Long creatorId;
    private String creatorName;
    private Long updaterId;
    private Instant updateTime;
    private Integer deleted;
    private Integer version;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getClientId() { return clientId; }
    public void setClientId(String clientId) { this.clientId = clientId; }
    public String getIssuerCode() { return issuerCode; }
    public void setIssuerCode(String issuerCode) { this.issuerCode = issuerCode; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getRedirectUris() { return redirectUris; }
    public void setRedirectUris(String redirectUris) { this.redirectUris = redirectUris; }
    public String getPostLogoutRedirectUris() { return postLogoutRedirectUris; }
    public void setPostLogoutRedirectUris(String postLogoutRedirectUris) { this.postLogoutRedirectUris = postLogoutRedirectUris; }
    public Integer getPkceRequired() { return pkceRequired; }
    public void setPkceRequired(Integer pkceRequired) { this.pkceRequired = pkceRequired; }
    public String getAllowedGrantTypes() { return allowedGrantTypes; }
    public void setAllowedGrantTypes(String allowedGrantTypes) { this.allowedGrantTypes = allowedGrantTypes; }
    public String getDefaultAudiences() { return defaultAudiences; }
    public void setDefaultAudiences(String defaultAudiences) { this.defaultAudiences = defaultAudiences; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Instant getCreateTime() { return createTime; }
    public void setCreateTime(Instant createTime) { this.createTime = createTime; }
    public Long getCreatorId() { return creatorId; }
    public void setCreatorId(Long creatorId) { this.creatorId = creatorId; }
    public String getCreatorName() { return creatorName; }
    public void setCreatorName(String creatorName) { this.creatorName = creatorName; }
    public Long getUpdaterId() { return updaterId; }
    public void setUpdaterId(Long updaterId) { this.updaterId = updaterId; }
    public Instant getUpdateTime() { return updateTime; }
    public void setUpdateTime(Instant updateTime) { this.updateTime = updateTime; }
    public Integer getDeleted() { return deleted; }
    public void setDeleted(Integer deleted) { this.deleted = deleted; }
    public Integer getVersion() { return version; }
    public void setVersion(Integer version) { this.version = version; }

    /**
     * 解析 redirect_uris JSON 数组为字符串列表。
     *
     * @return URI 列表，解析失败返回空列表
     */
    public List<String> redirectUriList() {
        return parseJsonArray(redirectUris);
    }

    /**
     * 解析 post_logout_redirect_uris JSON 数组为字符串列表。
     *
     * @return URI 列表，解析失败返回空列表
     */
    public List<String> postLogoutRedirectUriList() {
        return parseJsonArray(postLogoutRedirectUris);
    }

    private static List<String> parseJsonArray(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            com.fasterxml.jackson.databind.JsonNode node =
                    new com.fasterxml.jackson.databind.ObjectMapper().readTree(json);
            List<String> values = new java.util.ArrayList<>();
            node.forEach(n -> values.add(n.asText()));
            return values;
        } catch (Exception ex) {
            return List.of();
        }
    }
}
