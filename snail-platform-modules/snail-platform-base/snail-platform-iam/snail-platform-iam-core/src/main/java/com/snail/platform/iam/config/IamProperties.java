package com.snail.platform.iam.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * IAM 模块配置；与详细设计 §3.3 application.yml 基线一一对应。
 */
@ConfigurationProperties(prefix = "snail.iam")
public class IamProperties {

    /** 密码策略配置组。 */
    private final Password password = new Password();
    /** 启动种子配置组。 */
    private final Bootstrap bootstrap = new Bootstrap();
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
     * 获取启动种子配置组。
     *
     * @return 启动种子配置
     */
    public Bootstrap getBootstrap() {
        return bootstrap;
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
     * 启动种子配置：全新环境首次启动时自动补齐默认租户、平台超级管理员角色与 admin 账号，
     * 保证开箱可登录。全部条目幂等补缺（存在即跳过），不覆盖既有数据；
     * 生产环境应通过环境变量覆盖初始密码并尽快改密。
     */
    public static class Bootstrap {

        /** 启动种子总开关；false 时跳过全部补缺动作。 */
        private boolean enabled = true;
        /** 默认租户编码；不存在时自动创建并开启本地密码登录。 */
        private String tenantCode = "default";
        /** 默认租户显示名。 */
        private String tenantName = "平台默认租户";
        /** 超级管理员登录名；租户内不存在时自动开户。 */
        private String adminUsername = "admin";
        /** 超级管理员显示名。 */
        private String adminDisplayName = "系统管理员";
        /** 超级管理员初始密码（须满足密码策略：长度≥12 且至少三类字符）；生产经环境变量注入。 */
        private String adminPassword = "Admin@123456!";
        /** 超级管理员角色编码；租户内不存在时自动创建并授予全部已注册权限码。 */
        private String adminRoleCode = "PLATFORM_ADMIN";
        /**
         * 默认法人组织 ID（HRM LEGAL_ENTITY 的逻辑引用）。
         * JWT 契约要求 legal_entity_id 为正整数，故首次引导默认租户时须绑定一个法人组织；
         * 实际法人主数据由 HRM 启动种子创建，部署时若 ID 不同须同步覆盖本配置。
         */
        private Long defaultLegalEntityId = 1L;
        /** 启动期是否扫描 classpath 菜单清单并补缺菜单与权限码。 */
        private boolean menuEnabled = true;
        /**
         * 允许生效的模块 ID 白名单（逗号分隔，支持完整 ID 或 -/./后缀，如 iam,hrm,common）；
         * 为空表示应用 classpath 上全部已部署模块的菜单清单。
         */
        private String menuModules = "";
        /** 是否把清单菜单合并授权给超级管理员角色。 */
        private boolean menuGrantAdminRole = true;

        /**
         * 判断模块是否命中菜单清单白名单；白名单为空时全部放行。
         *
         * @param module 清单声明的模块 ID
         * @return true 表示该模块清单应被应用
         */
        public boolean matchesMenuModule(String module) {
            if (menuModules == null || menuModules.isBlank()) {
                return true;
            }
            for (String key : menuModules.split(",")) {
                String k = key.trim();
                if (!k.isEmpty() && (module.equals(k) || module.endsWith("-" + k)
                        || module.endsWith("." + k))) {
                    return true;
                }
            }
            return false;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getTenantCode() {
            return tenantCode;
        }

        public void setTenantCode(String tenantCode) {
            this.tenantCode = tenantCode;
        }

        public String getTenantName() {
            return tenantName;
        }

        public void setTenantName(String tenantName) {
            this.tenantName = tenantName;
        }

        public String getAdminUsername() {
            return adminUsername;
        }

        public void setAdminUsername(String adminUsername) {
            this.adminUsername = adminUsername;
        }

        public String getAdminDisplayName() {
            return adminDisplayName;
        }

        public void setAdminDisplayName(String adminDisplayName) {
            this.adminDisplayName = adminDisplayName;
        }

        public String getAdminPassword() {
            return adminPassword;
        }

        public void setAdminPassword(String adminPassword) {
            this.adminPassword = adminPassword;
        }

        public String getAdminRoleCode() {
            return adminRoleCode;
        }

        public void setAdminRoleCode(String adminRoleCode) {
            this.adminRoleCode = adminRoleCode;
        }

        public Long getDefaultLegalEntityId() {
            return defaultLegalEntityId;
        }

        public void setDefaultLegalEntityId(Long defaultLegalEntityId) {
            this.defaultLegalEntityId = defaultLegalEntityId;
        }

        public boolean isMenuEnabled() {
            return menuEnabled;
        }

        public void setMenuEnabled(boolean menuEnabled) {
            this.menuEnabled = menuEnabled;
        }

        public String getMenuModules() {
            return menuModules;
        }

        public void setMenuModules(String menuModules) {
            this.menuModules = menuModules;
        }

        public boolean isMenuGrantAdminRole() {
            return menuGrantAdminRole;
        }

        public void setMenuGrantAdminRole(boolean menuGrantAdminRole) {
            this.menuGrantAdminRole = menuGrantAdminRole;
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
