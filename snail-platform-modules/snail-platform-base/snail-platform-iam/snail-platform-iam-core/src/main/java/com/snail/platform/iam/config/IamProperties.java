package com.snail.platform.iam.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * IAM 模块配置；与详细设计 §3.3 application.yml 基线一一对应。
 */
@ConfigurationProperties(prefix = "snail.iam")
public class IamProperties {

    /** 密码策略配置组。 */
    private final Password password = new Password();
    /** 权限组装配置组。 */
    private final Permission permission = new Permission();
    /** 认证协同配置组。 */
    private final Auth auth = new Auth();
    /** Keycloak 配置即代码组。 */
    private final Keycloak keycloak = new Keycloak();
    /** 平台令牌签发配置组。 */
    private final Token token = new Token();

    /**
     * 获取密码策略配置组。
     *
     * @return 密码策略配置
     */
    public Password getPassword() {
        return password;
    }

    /**
     * 获取权限组装配置组。
     *
     * @return 权限组装配置
     */
    public Permission getPermission() {
        return permission;
    }

    /**
     * 获取认证协同配置组。
     *
     * @return 认证协同配置
     */
    public Auth getAuth() {
        return auth;
    }

    /**
     * 获取 Keycloak 配置组。
     *
     * @return Keycloak 配置
     */
    public Keycloak getKeycloak() {
        return keycloak;
    }

    /**
     * 获取平台令牌签发配置组。
     *
     * @return 平台令牌签发配置
     */
    public Token getToken() {
        return token;
    }

    /**
     * 平台令牌签发配置（账号密码登录，详细设计 §8）；私钥生产经环境变量注入。
     */
    public static class Token {

        /** 登录功能总开关，false 时 /login 返回 404 语义错误。 */
        private boolean enabled = true;
        /** iss 声明值，须与 issuers.platform.issuer-uri 一致；生产为 HTTPS 对外地址。 */
        private String issuerUri;
        /** aud 声明值，须与 issuers.platform.audiences 一致。 */
        private String audience = "snail-platform";
        /** 正常令牌有效期（秒），≤15 分钟与既有 TTL 约定一致。 */
        private int accessTtlSeconds = 900;
        /** 强改密受限令牌有效期（秒）。 */
        private int restrictedAccessTtlSeconds = 300;
        /** 私钥 PKCS#8 PEM；非空则注入使用不落库，空则首次使用自动生成并落 iam_token_key。 */
        private String privateKey = "";
        /** 旧密钥退役宽限期（秒），期内公钥仍在 JWKS 输出。 */
        private long keyRotationGraceSeconds = 86400;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getIssuerUri() {
            return issuerUri;
        }

        public void setIssuerUri(String issuerUri) {
            this.issuerUri = issuerUri;
        }

        public String getAudience() {
            return audience;
        }

        public void setAudience(String audience) {
            this.audience = audience;
        }

        public int getAccessTtlSeconds() {
            return accessTtlSeconds;
        }

        public void setAccessTtlSeconds(int accessTtlSeconds) {
            this.accessTtlSeconds = accessTtlSeconds;
        }

        public int getRestrictedAccessTtlSeconds() {
            return restrictedAccessTtlSeconds;
        }

        public void setRestrictedAccessTtlSeconds(int restrictedAccessTtlSeconds) {
            this.restrictedAccessTtlSeconds = restrictedAccessTtlSeconds;
        }

        public String getPrivateKey() {
            return privateKey;
        }

        public void setPrivateKey(String privateKey) {
            this.privateKey = privateKey;
        }

        public long getKeyRotationGraceSeconds() {
            return keyRotationGraceSeconds;
        }

        public void setKeyRotationGraceSeconds(long keyRotationGraceSeconds) {
            this.keyRotationGraceSeconds = keyRotationGraceSeconds;
        }
    }

    /**
     * 密码策略配置；默认值与详细设计 §3.3 基线一致。
     */
    public static class Password {

        /** 密码最小长度。 */
        private int minLength = 12;
        /** 历史防复用比对条数。 */
        private int historyCount = 5;
        /** 密码有效期天数。 */
        private int expiryDays = 90;
        /** 最大连续失败次数。 */
        private int maxFailedAttempts = 5;
        /** 锁定分钟数。 */
        private int lockMinutes = 15;
        /** 首次登录是否强制改密。 */
        private boolean forceChangeOnFirstLogin = true;
        /** HMAC-SHA256 密钥（Base64），生产由 Vault 注入；缺失时摘要失败关闭。 */
        private String hmacKey;

        public int getMinLength() {
            return minLength;
        }

        public void setMinLength(int minLength) {
            this.minLength = minLength;
        }

        public int getHistoryCount() {
            return historyCount;
        }

        public void setHistoryCount(int historyCount) {
            this.historyCount = historyCount;
        }

        public int getExpiryDays() {
            return expiryDays;
        }

        public void setExpiryDays(int expiryDays) {
            this.expiryDays = expiryDays;
        }

        public int getMaxFailedAttempts() {
            return maxFailedAttempts;
        }

        public void setMaxFailedAttempts(int maxFailedAttempts) {
            this.maxFailedAttempts = maxFailedAttempts;
        }

        public int getLockMinutes() {
            return lockMinutes;
        }

        public void setLockMinutes(int lockMinutes) {
            this.lockMinutes = lockMinutes;
        }

        public boolean isForceChangeOnFirstLogin() {
            return forceChangeOnFirstLogin;
        }

        public void setForceChangeOnFirstLogin(boolean forceChangeOnFirstLogin) {
            this.forceChangeOnFirstLogin = forceChangeOnFirstLogin;
        }

        public String getHmacKey() {
            return hmacKey;
        }

        public void setHmacKey(String hmacKey) {
            this.hmacKey = hmacKey;
        }
    }

    /**
     * 权限组装配置。
     */
    public static class Permission {

        /** 单令牌权限码上限，超限拒绝签发。 */
        private int maxPermissionsPerToken = 200;
        /** 权限变更刷新窗口（秒），前端须在该窗口内完成静默刷新。 */
        private int claimRefreshWindowSeconds = 300;

        public int getMaxPermissionsPerToken() {
            return maxPermissionsPerToken;
        }

        public void setMaxPermissionsPerToken(int maxPermissionsPerToken) {
            this.maxPermissionsPerToken = maxPermissionsPerToken;
        }

        public int getClaimRefreshWindowSeconds() {
            return claimRefreshWindowSeconds;
        }

        public void setClaimRefreshWindowSeconds(int claimRefreshWindowSeconds) {
            this.claimRefreshWindowSeconds = claimRefreshWindowSeconds;
        }
    }

    /**
     * 认证协同配置。
     */
    public static class Auth {

        /** PKCE 会话引用有效期（秒）。 */
        private int pkceSessionTtlSeconds = 600;
        /** Keycloak 授权端点基础 URL。 */
        private String authorizationUri;
        /** Keycloak Token 端点 URL。 */
        private String tokenUri;
        /** OIDC ID Token 预期发行方（必须与令牌 iss 精确一致）。 */
        private String issuerUri = "http://127.0.0.1:18081";
        /** OIDC JWK Set 地址（仅信任配置，不接受令牌指定）。 */
        private String jwkSetUri = "http://127.0.0.1:18081/jwks";
        /** 平台前端默认回调地址（供 login-url 组装 redirect_uri 兜底）。 */
        private String defaultRedirectUri;
        /** access token 有效期（秒），仅用于回调响应展示，真值以 Keycloak 签发为准。 */
        private int accessTokenLifetimeSeconds = 900;

        public int getPkceSessionTtlSeconds() {
            return pkceSessionTtlSeconds;
        }

        public void setPkceSessionTtlSeconds(int pkceSessionTtlSeconds) {
            this.pkceSessionTtlSeconds = pkceSessionTtlSeconds;
        }

        public String getAuthorizationUri() {
            return authorizationUri;
        }

        public void setAuthorizationUri(String authorizationUri) {
            this.authorizationUri = authorizationUri;
        }

        public String getTokenUri() {
            return tokenUri;
        }

        public void setTokenUri(String tokenUri) {
            this.tokenUri = tokenUri;
        }

        public String getIssuerUri() {
            return issuerUri;
        }

        public void setIssuerUri(String issuerUri) {
            this.issuerUri = issuerUri;
        }

        public String getJwkSetUri() {
            return jwkSetUri;
        }

        public void setJwkSetUri(String jwkSetUri) {
            this.jwkSetUri = jwkSetUri;
        }

        public String getDefaultRedirectUri() {
            return defaultRedirectUri;
        }

        public void setDefaultRedirectUri(String defaultRedirectUri) {
            this.defaultRedirectUri = defaultRedirectUri;
        }

        public int getAccessTokenLifetimeSeconds() {
            return accessTokenLifetimeSeconds;
        }

        public void setAccessTokenLifetimeSeconds(int accessTokenLifetimeSeconds) {
            this.accessTokenLifetimeSeconds = accessTokenLifetimeSeconds;
        }
    }

    /**
     * Keycloak 配置即代码组。
     */
    public static class Keycloak {

        /** 是否启用 Admin API 调用；本地未部署 Keycloak 时保持 false 走降级路径。 */
        private boolean enabled = false;
        /** Keycloak Base URL。 */
        private String baseUrl;
        /** Realm 名称。 */
        private String realm;
        /** 具备 realm 管理权限的 client credentials（生产经 Vault 注入）。 */
        private String adminClientId;
        /** Admin client secret。 */
        private String adminClientSecret;
        /** 首次登录强制改密 Required Action 别名。 */
        private String updatePasswordAction = "UPDATE_PASSWORD";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getRealm() {
            return realm;
        }

        public void setRealm(String realm) {
            this.realm = realm;
        }

        public String getAdminClientId() {
            return adminClientId;
        }

        public void setAdminClientId(String adminClientId) {
            this.adminClientId = adminClientId;
        }

        public String getAdminClientSecret() {
            return adminClientSecret;
        }

        public void setAdminClientSecret(String adminClientSecret) {
            this.adminClientSecret = adminClientSecret;
        }

        public String getUpdatePasswordAction() {
            return updatePasswordAction;
        }

        public void setUpdatePasswordAction(String updatePasswordAction) {
            this.updatePasswordAction = updatePasswordAction;
        }
    }
}
