package com.snail.platform.framework.security.config;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 安全统一配置（snail.security.*）。
 *
 * <p>启用安全后必须至少配置一个可信发行方；配置校验失败必须阻止应用启动，
 * 错误信息包含完整属性路径与发行方逻辑名，但不输出令牌、密钥或证书内容。</p>
 */
@ConfigurationProperties(prefix = "snail.security")
public class SnailSecurityProperties implements InitializingBean {

    /** 时钟偏差上限：超过该值的 clock-skew 配置视为配置错误。 */
    static final Duration MAX_CLOCK_SKEW = Duration.ofMinutes(5);

    /** JWKS 连接超时上限。 */
    static final Duration MAX_JWK_CONNECT_TIMEOUT = Duration.ofSeconds(10);

    /** JWKS 读取超时上限。 */
    static final Duration MAX_JWK_READ_TIMEOUT = Duration.ofSeconds(30);

    /** 公钥缓存 TTL 上限：过期后必须重新校验，不允许无限期沿用旧公钥。 */
    static final Duration MAX_JWK_CACHE_TTL = Duration.ofHours(24);

    /** 未知 kid 刷新最小间隔上限。 */
    static final Duration MAX_JWK_MIN_REFRESH_INTERVAL = Duration.ofMinutes(10);

    /** 允许的签名算法白名单：仅接受明确的非对称算法。 */
    static final Set<String> ALLOWED_ALGORITHMS =
            Set.of("RS256", "RS384", "RS512", "PS256", "PS384", "PS512", "ES256", "ES384", "ES512");

    /** permit-paths 中禁止出现的通配符与正则元字符。 */
    private static final String FORBIDDEN_PATH_CHARS = "*?{}[]^$|+()\\";

    /**
     * 是否启用安全自动装配；false 只能由应用显式配置，
     * 表示不注册安全过滤链并记录风险告警。
     */
    private boolean enabled = true;

    /** 免认证请求的精确路径；必须以 / 开头，拒绝空元素、重复项、通配符和正则。 */
    private List<String> permitPaths = new ArrayList<>();

    /** 可信发行方集合，键为稳定逻辑名；启用安全时至少配置一项。 */
    private Map<String, IssuerProperties> issuers = new LinkedHashMap<>();

    /** JWK 获取与缓存配置。 */
    private JwkProperties jwk = new JwkProperties();

    /** 无用户系统任务的显式系统主体；未配置时相关任务必须拒绝执行。 */
    private SystemPrincipalProperties systemPrincipal;

    /**
     * 是否显式允许本机回环地址使用 HTTP 作为 issuer-uri / jwk-set-uri；
     * 默认 false，仅测试配置可显式开启，生产配置必须使用 HTTPS。
     */
    private boolean allowInsecureLocalhost = false;

    @Override
    public void afterPropertiesSet() {
        validate();
    }

    /**
     * 校验配置项；错误信息包含属性路径与发行方逻辑名，不包含任何敏感值。
     */
    public void validate() {
        validatePermitPaths();
        validateJwk();
        validateSystemPrincipal();
        if (enabled) {
            validateIssuers();
        }
    }

    private void validatePermitPaths() {
        if (permitPaths == null) {
            throw invalidValue("snail.security.permit-paths", null, "不能为空");
        }
        Set<String> seen = new HashSet<>();
        for (String path : permitPaths) {
            if (path == null || path.isBlank()) {
                throw invalidValue("snail.security.permit-paths", path, "不能包含空白元素");
            }
            if (!path.startsWith("/")) {
                throw invalidValue("snail.security.permit-paths", path, "必须以 / 开头");
            }
            if (!seen.add(path)) {
                throw invalidValue("snail.security.permit-paths", path, "路径重复");
            }
            for (char c : FORBIDDEN_PATH_CHARS.toCharArray()) {
                if (path.indexOf(c) >= 0) {
                    throw invalidValue("snail.security.permit-paths", path, "不允许通配符或正则元字符");
                }
            }
        }
    }

    private void validateJwk() {
        if (jwk == null) {
            throw invalidValue("snail.security.jwk", null, "不能为空");
        }
        requirePositiveDuration("snail.security.jwk.connect-timeout", jwk.getConnectTimeout(),
                MAX_JWK_CONNECT_TIMEOUT, "必须为正有限值");
        requirePositiveDuration("snail.security.jwk.read-timeout", jwk.getReadTimeout(),
                MAX_JWK_READ_TIMEOUT, "必须为正有限值");
        requirePositiveDuration("snail.security.jwk.cache-ttl", jwk.getCacheTtl(),
                MAX_JWK_CACHE_TTL, "必须为正有限值");
        requirePositiveDuration("snail.security.jwk.min-refresh-interval", jwk.getMinRefreshInterval(),
                MAX_JWK_MIN_REFRESH_INTERVAL, "必须为正有限值");
        if (jwk.getCacheTtl().compareTo(jwk.getMinRefreshInterval()) <= 0) {
            // Nimbus JWKSourceBuilder 要求限频间隔严格小于缓存 TTL，提前按配置路径报错
            throw invalidValue("snail.security.jwk.cache-ttl", jwk.getCacheTtl(),
                    "必须大于 snail.security.jwk.min-refresh-interval");
        }
    }

    private void validateSystemPrincipal() {
        if (systemPrincipal == null) {
            // 系统主体允许缺省：未配置时相关任务在运行期拒绝，不在启动期报错
            return;
        }
        if (systemPrincipal.getOperatorId() == null || systemPrincipal.getOperatorId() <= 0) {
            throw invalidValue("snail.security.system-principal.operator-id",
                    systemPrincipal.getOperatorId(), "必须为正整数");
        }
        String displayName = systemPrincipal.getDisplayName();
        if (displayName == null || displayName.isBlank() || displayName.trim().length() > 64) {
            throw invalidValue("snail.security.system-principal.display-name", displayName,
                    "去除首尾空白后必须非空且不超过 64 字符");
        }
        if (systemPrincipal.isAllTenants()) {
            if (systemPrincipal.getTenantIds() != null && !systemPrincipal.getTenantIds().isEmpty()) {
                throw invalidValue("snail.security.system-principal.tenant-ids",
                        systemPrincipal.getTenantIds(), "配置全局范围时不得再指定租户集合");
            }
            return;
        }
        List<Long> tenantIds = systemPrincipal.getTenantIds();
        if (tenantIds == null || tenantIds.isEmpty()) {
            throw invalidValue("snail.security.system-principal.tenant-ids", tenantIds,
                    "未配置全局范围时必须指定至少一个可信租户");
        }
        Set<Long> seen = new HashSet<>();
        for (Long tenantId : tenantIds) {
            if (tenantId == null || tenantId <= 0) {
                throw invalidValue("snail.security.system-principal.tenant-ids", tenantId, "必须为正整数");
            }
            if (!seen.add(tenantId)) {
                throw invalidValue("snail.security.system-principal.tenant-ids", tenantId, "租户重复");
            }
        }
    }

    private void validateIssuers() {
        if (issuers == null || issuers.isEmpty()) {
            throw invalidValue("snail.security.issuers", issuers, "启用安全时必须至少配置一个可信发行方");
        }
        Set<String> issuerUris = new HashSet<>();
        for (Map.Entry<String, IssuerProperties> entry : issuers.entrySet()) {
            String name = entry.getKey();
            IssuerProperties issuer = entry.getValue();
            if (name == null || name.isBlank()) {
                throw invalidValue("snail.security.issuers.<name>", name, "发行方逻辑名不能为空白");
            }
            if (issuer == null) {
                throw invalidValue("snail.security.issuers." + name, null, "发行方配置不能为空");
            }
            String issuerPath = "snail.security.issuers." + name;
            URI issuerUri = requireAbsoluteUri(issuerPath + ".issuer-uri", issuer.getIssuerUri());
            URI jwkSetUri = requireAbsoluteUri(issuerPath + ".jwk-set-uri", issuer.getJwkSetUri());
            requireHttps(issuerPath + ".issuer-uri", issuerUri);
            requireHttps(issuerPath + ".jwk-set-uri", jwkSetUri);
            if (!issuerUris.add(issuer.getIssuerUri().trim())) {
                throw new IllegalArgumentException(
                        "配置项 " + issuerPath + ".issuer-uri 与其他发行方重复，一个 issuer-uri 只能属于一个发行方逻辑名");
            }
            requireNonEmptyList(issuerPath + ".audiences", issuer.getAudiences(), "必须至少配置一个受众");
            requireNonEmptyList(issuerPath + ".algorithms", issuer.getAlgorithms(), "必须至少配置一个签名算法");
            for (String algorithm : issuer.getAlgorithms()) {
                if (algorithm == null || !ALLOWED_ALGORITHMS.contains(algorithm)) {
                    throw invalidValue(issuerPath + ".algorithms", algorithm,
                            "仅允许明确的非对称算法（如 RS256、PS256、ES256），拒绝 none、HS* 及未列出算法");
                }
            }
            requireNonNegativeDuration(issuerPath + ".clock-skew", issuer.getClockSkew(),
                    MAX_CLOCK_SKEW, "必须为非负有限值");
        }
    }

    private URI requireAbsoluteUri(String propertyPath, String value) {
        if (value == null || value.isBlank()) {
            throw invalidValue(propertyPath, value, "必须为绝对 URI");
        }
        URI uri;
        try {
            uri = URI.create(value.trim());
        } catch (IllegalArgumentException ex) {
            throw invalidValue(propertyPath, value, "不是合法的 URI");
        }
        if (!uri.isAbsolute()) {
            throw invalidValue(propertyPath, value, "必须为绝对 URI");
        }
        return uri;
    }

    private void requireHttps(String propertyPath, URI uri) {
        String host = uri.getHost();
        boolean localhost = "localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host);
        // 生产配置必须使用 HTTPS；测试环境的例外必须由显式配置 allow-insecure-localhost 开启
        boolean insecureLocalhostAllowed = allowInsecureLocalhost && localhost;
        if ("https".equalsIgnoreCase(uri.getScheme())
                || (insecureLocalhostAllowed && "http".equalsIgnoreCase(uri.getScheme()))) {
            return;
        }
        throw invalidValue(propertyPath, uri, "必须使用 HTTPS（测试环境需显式开启 snail.security.allow-insecure-localhost）");
    }

    private void requireNonEmptyList(String propertyPath, List<String> values, String reason) {
        if (values == null || values.isEmpty()) {
            throw invalidValue(propertyPath, values, reason);
        }
        Set<String> seen = new HashSet<>();
        for (String value : values) {
            if (value == null || value.isBlank()) {
                throw invalidValue(propertyPath, value, "不能包含空白元素");
            }
            if (!seen.add(value)) {
                throw invalidValue(propertyPath, value, "元素重复");
            }
        }
    }

    private void requirePositiveDuration(String propertyPath, Duration value, Duration max, String reason) {
        if (value == null || value.isZero() || value.isNegative() || value.compareTo(max) > 0) {
            throw invalidValue(propertyPath, value, reason + "，且不超过 " + max);
        }
    }

    private void requireNonNegativeDuration(String propertyPath, Duration value, Duration max, String reason) {
        if (value == null || value.isNegative() || value.compareTo(max) > 0) {
            throw invalidValue(propertyPath, value, reason + "，且不超过 " + max);
        }
    }

    private static IllegalArgumentException invalidValue(String propertyPath, Object value, String reason) {
        String displayed = value == null ? "null" : "「" + value + "」";
        return new IllegalArgumentException("配置项 " + propertyPath + " 的值 " + displayed + " 非法：" + reason);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public List<String> getPermitPaths() {
        return permitPaths;
    }

    public void setPermitPaths(List<String> permitPaths) {
        this.permitPaths = permitPaths;
    }

    public Map<String, IssuerProperties> getIssuers() {
        return issuers;
    }

    public void setIssuers(Map<String, IssuerProperties> issuers) {
        this.issuers = issuers;
    }

    public JwkProperties getJwk() {
        return jwk;
    }

    public void setJwk(JwkProperties jwk) {
        this.jwk = jwk;
    }

    public SystemPrincipalProperties getSystemPrincipal() {
        return systemPrincipal;
    }

    public void setSystemPrincipal(SystemPrincipalProperties systemPrincipal) {
        this.systemPrincipal = systemPrincipal;
    }

    public boolean isAllowInsecureLocalhost() {
        return allowInsecureLocalhost;
    }

    public void setAllowInsecureLocalhost(boolean allowInsecureLocalhost) {
        this.allowInsecureLocalhost = allowInsecureLocalhost;
    }

    /** 单个可信发行方配置。 */
    public static class IssuerProperties {

        /** 该发行方的可信 iss 精确值；令牌的 iss 必须与之完全相等，逻辑名不能代替 iss。 */
        private String issuerUri;

        /** 该发行方 JWK Set 的可信地址；只能取自配置，不得由令牌内容动态拼接。 */
        private String jwkSetUri;

        /** 本资源服务接受的 aud 值集合；令牌的 aud 必须包含其中至少一个精确值。 */
        private List<String> audiences;

        /** 签名算法白名单；仅接受明确的非对称算法。 */
        private List<String> algorithms;

        /** 校验 exp、nbf、iat 时允许的时钟偏差。 */
        private Duration clockSkew = Duration.ofSeconds(30);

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

        public List<String> getAudiences() {
            return audiences;
        }

        public void setAudiences(List<String> audiences) {
            this.audiences = audiences;
        }

        public List<String> getAlgorithms() {
            return algorithms;
        }

        public void setAlgorithms(List<String> algorithms) {
            this.algorithms = algorithms;
        }

        public Duration getClockSkew() {
            return clockSkew;
        }

        public void setClockSkew(Duration clockSkew) {
            this.clockSkew = clockSkew;
        }
    }

    /** JWK 获取与缓存配置。 */
    public static class JwkProperties {

        /** 获取 JWKS 的连接超时。 */
        private Duration connectTimeout = Duration.ofSeconds(2);

        /** 获取 JWKS 的读取超时。 */
        private Duration readTimeout = Duration.ofSeconds(5);

        /** 成功获取公钥的最长缓存时长；过期后必须重新校验。 */
        private Duration cacheTtl = Duration.ofMinutes(5);

        /** 未知 kid 触发刷新及失败后重试的最小间隔，防止令牌放大 JWKS 请求。 */
        private Duration minRefreshInterval = Duration.ofSeconds(30);

        public Duration getConnectTimeout() {
            return connectTimeout;
        }

        public void setConnectTimeout(Duration connectTimeout) {
            this.connectTimeout = connectTimeout;
        }

        public Duration getReadTimeout() {
            return readTimeout;
        }

        public void setReadTimeout(Duration readTimeout) {
            this.readTimeout = readTimeout;
        }

        public Duration getCacheTtl() {
            return cacheTtl;
        }

        public void setCacheTtl(Duration cacheTtl) {
            this.cacheTtl = cacheTtl;
        }

        public Duration getMinRefreshInterval() {
            return minRefreshInterval;
        }

        public void setMinRefreshInterval(Duration minRefreshInterval) {
            this.minRefreshInterval = minRefreshInterval;
        }
    }

    /** 无用户系统任务的显式系统主体配置。 */
    public static class SystemPrincipalProperties {

        /** 系统主体操作者 ID，必须为正整数。 */
        private Long operatorId;

        /** 系统主体显示名，去除首尾空白后非空且不超过 64 字符。 */
        private String displayName;

        /** 是否允许绑定任意可信租户的全局范围；与 tenant-ids 互斥。 */
        private boolean allTenants;

        /** 允许绑定租户 ID 集合；未开启全局范围时必须至少配置一项。 */
        private List<Long> tenantIds = new ArrayList<>();

        public Long getOperatorId() {
            return operatorId;
        }

        public void setOperatorId(Long operatorId) {
            this.operatorId = operatorId;
        }

        public String getDisplayName() {
            return displayName;
        }

        public void setDisplayName(String displayName) {
            this.displayName = displayName;
        }

        public boolean isAllTenants() {
            return allTenants;
        }

        public void setAllTenants(boolean allTenants) {
            this.allTenants = allTenants;
        }

        public List<Long> getTenantIds() {
            return tenantIds;
        }

        public void setTenantIds(List<Long> tenantIds) {
            this.tenantIds = tenantIds;
        }
    }
}
