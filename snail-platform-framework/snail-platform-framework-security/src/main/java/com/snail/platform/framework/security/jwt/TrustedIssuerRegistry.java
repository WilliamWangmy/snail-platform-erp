package com.snail.platform.framework.security.jwt;

import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jose.util.DefaultResourceRetriever;
import com.snail.platform.framework.security.config.SnailSecurityProperties;
import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

/**
 * 本地可信发行方注册表。
 *
 * <p>每个发行方构建独立的 JWT 解码器：JWK 只从已配置 jwk-set-uri 获取，
 * 按 cache-ttl 缓存并受连接/读取超时约束；未知 kid 刷新受
 * min-refresh-interval 限频；刷新失败或 JWKS 不可用时认证失败关闭。
 * iss 只用于选择本地规则，不用于拼接或拉取 JWK 地址。</p>
 */
public final class TrustedIssuerRegistry {

    /** issuer-uri（iss 精确值）到发行方登记的索引。 */
    private final Map<String, IssuerRegistration> byIssuerUri;

    private TrustedIssuerRegistry(Map<String, IssuerRegistration> byIssuerUri) {
        this.byIssuerUri = Map.copyOf(byIssuerUri);
    }

    /**
     * 从安全配置构建注册表；假设配置已通过启动校验。
     *
     * @param properties 安全配置
     * @return 注册表
     */
    public static TrustedIssuerRegistry from(SnailSecurityProperties properties) {
        Objects.requireNonNull(properties, "properties");
        SnailSecurityProperties.JwkProperties jwkConfig = properties.getJwk();
        Map<String, IssuerRegistration> registrations = new LinkedHashMap<>();
        properties.getIssuers().forEach((logicalName, issuerConfig) -> {
            List<SignatureAlgorithm> algorithms = parseAlgorithms(issuerConfig.getAlgorithms());
            String issuerUri = issuerConfig.getIssuerUri().trim();
            String jwkSetUri = issuerConfig.getJwkSetUri().trim();
            JwtDecoder decoder = buildDecoder(issuerUri, jwkSetUri, issuerConfig, algorithms, jwkConfig);
            registrations.put(issuerUri, new IssuerRegistration(
                    logicalName,
                    issuerUri,
                    jwkSetUri,
                    List.copyOf(issuerConfig.getAudiences()),
                    algorithms,
                    issuerConfig.getClockSkew(),
                    decoder));
        });
        return new TrustedIssuerRegistry(registrations);
    }

    /**
     * 按令牌 iss 精确查找发行方登记；iss 只作本地索引。
     *
     * @param issuerUri 令牌 iss
     * @return 发行方登记，未登记时为空
     */
    public IssuerRegistration findByIssuerUri(String issuerUri) {
        if (issuerUri == null || issuerUri.isBlank()) {
            return null;
        }
        return byIssuerUri.get(issuerUri);
    }

    private static List<SignatureAlgorithm> parseAlgorithms(List<String> configured) {
        // 配置校验已确保非空且均为白名单内的非对称算法
        Set<SignatureAlgorithm> algorithms = new LinkedHashSet<>();
        for (String name : configured) {
            algorithms.add(SignatureAlgorithm.valueOf(name));
        }
        return List.copyOf(algorithms);
    }

    private static JwtDecoder buildDecoder(String issuerUri,
                                           String jwkSetUri,
                                           SnailSecurityProperties.IssuerProperties issuerConfig,
                                           List<SignatureAlgorithm> algorithms,
                                           SnailSecurityProperties.JwkProperties jwkConfig) {
        JWKSource<SecurityContext> jwkSource = buildJwkSource(jwkSetUri, jwkConfig);
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSource(jwkSource)
                .jwsAlgorithms(set -> set.addAll(algorithms))
                .build();
        // 验签通过后仍须执行时间窗口、iat 必填与未来偏差、iss 精确匹配与声明契约校验
        JwtTimestampValidator timestampValidator = new JwtTimestampValidator(issuerConfig.getClockSkew());
        // exp、nbf 均为 IAM 契约必填声明，缺失时不得建立认证
        timestampValidator.setAllowEmptyExpiryClaim(false);
        timestampValidator.setAllowEmptyNotBeforeClaim(false);
        OAuth2TokenValidator<org.springframework.security.oauth2.jwt.Jwt> validator =
                new DelegatingOAuth2TokenValidator<>(
                        timestampValidator,
                        new SnailIssuedAtValidator(issuerConfig.getClockSkew()),
                        new JwtIssuerValidator(issuerUri),
                        new SnailJwtClaimContractValidator(issuerConfig.getAudiences()));
        decoder.setJwtValidator(validator);
        return decoder;
    }

    private static JWKSource<SecurityContext> buildJwkSource(String jwkSetUri,
                                                             SnailSecurityProperties.JwkProperties jwkConfig) {
        try {
            URI uri = URI.create(jwkSetUri);
            // JWKS 获取受连接/读取超时约束，只能访问配置地址
            DefaultResourceRetriever retriever = new DefaultResourceRetriever(
                    (int) jwkConfig.getConnectTimeout().toMillis(),
                    (int) jwkConfig.getReadTimeout().toMillis());
            long cacheTtlMillis = jwkConfig.getCacheTtl().toMillis();
            // 未知 kid 刷新的合并窗口：以连接+读取超时为上限，防止刷新无限等待
            long refreshTimeoutMillis = jwkConfig.getReadTimeout().plus(jwkConfig.getConnectTimeout()).toMillis();
            long minRefreshIntervalMillis = jwkConfig.getMinRefreshInterval().toMillis();
            // cache-ttl 控制缓存上限并关闭后台预刷新；未知 kid 仍会触发按需刷新，
            // rate-limited 按 min-refresh-interval 限频并合并并发刷新请求
            return JWKSourceBuilder.create(uri.toURL(), retriever)
                    .cache(cacheTtlMillis, refreshTimeoutMillis)
                    .refreshAheadCache(false)
                    .rateLimited(minRefreshIntervalMillis)
                    .build();
        } catch (java.io.IOException ex) {
            throw new IllegalArgumentException("invalid configured jwk-set-uri: " + jwkSetUri, ex);
        }
    }
}
