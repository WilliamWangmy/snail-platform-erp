package com.snail.platform.iam.infrastructure.persistence.po.sso;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import java.time.Instant;

/**
 * 客户端注册持久化对象，对应 iam_client；平台表，redirect_uris 为精确白名单。
 */
@TableName("iam_client")
public class ClientPo {

    /** 主键，数据库自增。 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 客户端标识，全局唯一。 */
    private String clientId;

    /** 发行方编码，逻辑引用 iam_idp_issuer.code。 */
    private String issuerCode;

    /** 客户端显示名。 */
    private String name;

    /** 回调地址精确白名单 JSON 数组。 */
    private String redirectUris;

    /** 登出后跳转地址精确白名单 JSON 数组。 */
    private String postLogoutRedirectUris;

    /** 是否强制 PKCE：1=是。 */
    private Integer pkceRequired;

    /** 允许的授权流程类型 JSON 数组（authorization_code/refresh_token）。 */
    private String allowedGrantTypes;

    /** 默认 audience JSON 数组。 */
    private String defaultAudiences;

    /** 状态（ENABLED/DISABLED）。 */
    private String status;

    /** 创建时间（UTC），由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private Instant createTime;







    /** 创建人 ID，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private Long creatorId;
    /** 创建人姓名快照，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT)
    private String creatorName;
    /** 最后更新人 ID，由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Long updaterId;
    /** 最后更新时间（UTC），由框架审计填充器写入。 */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private Instant updateTime;
    /** 逻辑删除标记。 */
    @TableLogic
    private Integer deleted;
    /** 乐观锁版本号。 */
    @Version
    private Integer version;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getClientId() {
        return clientId;
    }

    public void setClientId(String clientId) {
        this.clientId = clientId;
    }

    public String getIssuerCode() {
        return issuerCode;
    }

    public void setIssuerCode(String issuerCode) {
        this.issuerCode = issuerCode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getRedirectUris() {
        return redirectUris;
    }

    public void setRedirectUris(String redirectUris) {
        this.redirectUris = redirectUris;
    }

    public String getPostLogoutRedirectUris() {
        return postLogoutRedirectUris;
    }

    public void setPostLogoutRedirectUris(String postLogoutRedirectUris) {
        this.postLogoutRedirectUris = postLogoutRedirectUris;
    }

    public Integer getPkceRequired() {
        return pkceRequired;
    }

    public void setPkceRequired(Integer pkceRequired) {
        this.pkceRequired = pkceRequired;
    }

    public String getAllowedGrantTypes() {
        return allowedGrantTypes;
    }

    public void setAllowedGrantTypes(String allowedGrantTypes) {
        this.allowedGrantTypes = allowedGrantTypes;
    }

    public String getDefaultAudiences() {
        return defaultAudiences;
    }

    public void setDefaultAudiences(String defaultAudiences) {
        this.defaultAudiences = defaultAudiences;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Instant getCreateTime() {
        return createTime;
    }

    public void setCreateTime(Instant createTime) {
        this.createTime = createTime;
    }

    /**
     * 解析回调地址白名单；空或非法时返回空列表（调用方以未命中拒绝）。
     *
     * @return 回调地址列表
     */
    public java.util.List<String> redirectUriList() {
        return parseJsonList(redirectUris);
    }

    /**
     * 解析登出跳转白名单；空或非法时返回空列表。
     *
     * @return 登出跳转地址列表
     */
    public java.util.List<String> postLogoutRedirectUriList() {
        return parseJsonList(postLogoutRedirectUris);
    }

    /**
     * 解析 JSON 字符串数组文本；空或非法时返回空列表。
     *
     * @param json JSON 数组文本
     * @return 字符串列表
     */
    private static java.util.List<String> parseJsonList(String json) {
        if (json == null || json.isBlank()) {
            return java.util.List.of();
        }
        try {
            com.fasterxml.jackson.databind.JsonNode node =
                    new com.fasterxml.jackson.databind.ObjectMapper().readTree(json);
            java.util.List<String> values = new java.util.ArrayList<>();
            node.forEach(n -> values.add(n.asText()));
            return values;
        } catch (Exception ex) {
            return java.util.List.of();
        }
    }


    public Long getCreatorId() {
        return creatorId;
    }

    public void setCreatorId(Long creatorId) {
        this.creatorId = creatorId;
    }
    public String getCreatorName() {
        return creatorName;
    }

    public void setCreatorName(String creatorName) {
        this.creatorName = creatorName;
    }
    public Long getUpdaterId() {
        return updaterId;
    }

    public void setUpdaterId(Long updaterId) {
        this.updaterId = updaterId;
    }
    public Instant getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(Instant updateTime) {
        this.updateTime = updateTime;
    }

    public Integer getDeleted() {
        return deleted;
    }

    public void setDeleted(Integer deleted) {
        this.deleted = deleted;
    }
    public Integer getVersion() {
        return version;
    }

    public void setVersion(Integer version) {
        this.version = version;
    }}
