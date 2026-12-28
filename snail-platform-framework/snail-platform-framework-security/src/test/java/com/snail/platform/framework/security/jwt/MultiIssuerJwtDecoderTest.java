package com.snail.platform.framework.security.jwt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JWSAlgorithm;
import com.snail.platform.framework.security.config.SnailSecurityProperties;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

/**
 * 多发行方 JWT 校验与 JWK 生命周期测试。
 *
 * <p>覆盖：合法令牌按发行方通过、未登记发行方拒绝、HS* 对称算法与 kid 缺失、
 * 错误签名拒绝、时间窗口与声明契约拒绝、未知 kid 限频刷新与密钥轮换、
 * JWKS 不可用失败关闭。</p>
 */
class MultiIssuerJwtDecoderTest {

    private static final String ISSUER = "https://iam.test";
    private static final String AUDIENCE = "erp-platform";

    private static JwtTestSupport.JwksServer jwksServer;
    private static JwtTestSupport.TestKey key1;
    private static JwtTestSupport.TestKey key2;

    @BeforeAll
    static void setUp() throws Exception {
        jwksServer = JwtTestSupport.JwksServer.start();
        key1 = JwtTestSupport.TestKey.generate("k1");
        key2 = JwtTestSupport.TestKey.generate("k2");
        jwksServer.publish(key1);
    }

    @AfterAll
    static void tearDown() {
        jwksServer.close();
    }

    private TrustedIssuerRegistry registry(long minRefreshIntervalMillis) {
        return registry(minRefreshIntervalMillis, 60);
    }

    private TrustedIssuerRegistry registry(long minRefreshIntervalMillis, long cacheTtlSeconds) {
        return registry(minRefreshIntervalMillis, cacheTtlSeconds, jwksServer.jwkSetUri());
    }

    private TrustedIssuerRegistry registry(long minRefreshIntervalMillis, long cacheTtlSeconds, String jwkSetUri) {
        SnailSecurityProperties properties = new SnailSecurityProperties();
        SnailSecurityProperties.IssuerProperties issuer = new SnailSecurityProperties.IssuerProperties();
        issuer.setIssuerUri(ISSUER);
        issuer.setJwkSetUri(jwkSetUri);
        issuer.setAudiences(List.of(AUDIENCE));
        issuer.setAlgorithms(List.of("RS256"));
        issuer.setClockSkew(Duration.ofSeconds(60));
        properties.setIssuers(Map.of("iam", issuer));
        SnailSecurityProperties.JwkProperties jwk = properties.getJwk();
        jwk.setConnectTimeout(Duration.ofSeconds(2));
        jwk.setReadTimeout(Duration.ofSeconds(2));
        jwk.setCacheTtl(Duration.ofSeconds(cacheTtlSeconds));
        // 测试用较短限频窗口，验证未知 kid 刷新与限频行为
        jwk.setMinRefreshInterval(Duration.ofMillis(minRefreshIntervalMillis));
        return TrustedIssuerRegistry.from(properties);
    }

    @Test
    void shouldAcceptValidTokenFromRegisteredIssuer() {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300));
        String token = JwtTestSupport.sign(key1, JWSAlgorithm.RS256, JwtTestSupport.userClaims(ISSUER));
        Jwt jwt = decoder.decode(token);
        assertThat(jwt.getSubject()).isEqualTo("sub-abc");
        assertThat(jwt.getClaimAsString("principal_type")).isEqualTo("user");
    }

    @Test
    void shouldRejectRevokedToken() {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300),
                List.of(jwt -> true));
        String token = JwtTestSupport.sign(key1, JWSAlgorithm.RS256, JwtTestSupport.userClaims(ISSUER));
        assertThatThrownBy(() -> decoder.decode(token))
                .isInstanceOf(InvalidBearerTokenException.class)
                .hasMessageContaining("revoked");
    }

    @Test
    void shouldFailClosedWhenRevocationCheckErrors() {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300),
                List.of(jwt -> {
                    throw new IllegalStateException("revocation store unavailable");
                }));
        String token = JwtTestSupport.sign(key1, JWSAlgorithm.RS256, JwtTestSupport.userClaims(ISSUER));
        assertThatThrownBy(() -> decoder.decode(token))
                .isInstanceOf(InvalidBearerTokenException.class)
                .hasMessageContaining("revocation state");
    }

    @Test
    void shouldRejectUnknownIssuer() {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300));
        String token = JwtTestSupport.sign(key1, JWSAlgorithm.RS256,
                JwtTestSupport.userClaims("https://evil.example.com"));
        assertThatThrownBy(() -> decoder.decode(token))
                .isInstanceOf(InvalidBearerTokenException.class)
                .hasMessageContaining("not a trusted issuer");
    }

    @Test
    void shouldRejectMalformedToken() {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300));
        assertThatThrownBy(() -> decoder.decode("not-a-jwt"))
                .isInstanceOf(InvalidBearerTokenException.class);
        assertThatThrownBy(() -> decoder.decode(" ")).isInstanceOf(InvalidBearerTokenException.class);
    }

    @Test
    void shouldRejectTokenWithoutKid() {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300));
        try {
            com.nimbusds.jwt.SignedJWT unsigned = new com.nimbusds.jwt.SignedJWT(
                    new com.nimbusds.jose.JWSHeader.Builder(JWSAlgorithm.RS256).build(),
                    JwtTestSupport.userClaims(ISSUER).build());
            unsigned.sign(new com.nimbusds.jose.crypto.RSASSASigner(key1.privateKey()));
            String token = unsigned.serialize();
            assertThatThrownBy(() -> decoder.decode(token))
                    .isInstanceOf(InvalidBearerTokenException.class)
                    .hasMessageContaining("kid");
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Test
    void shouldRejectSymmetricAlgorithmToken() {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300));
        String token = JwtTestSupport.signHmac("shared-secret-0123456789-0123456789", "k1",
                JwtTestSupport.userClaims(ISSUER));
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void shouldRejectWrongSignature() {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300, 60));
        // kid=k1 与 JWKS 一致，但私钥与发布公钥不配对，签名校验必须失败
        JwtTestSupport.TestKey forgedPair = JwtTestSupport.TestKey.generate("k1");
        String token = JwtTestSupport.sign(forgedPair, JWSAlgorithm.RS256, JwtTestSupport.userClaims(ISSUER));
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void shouldRejectExpiredToken() {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300, 60));
        java.util.Date past = new java.util.Date(System.currentTimeMillis() - 600_000);
        com.nimbusds.jwt.JWTClaimsSet.Builder claims = JwtTestSupport.userClaims(ISSUER)
                .issueTime(past)
                .notBeforeTime(past)
                .expirationTime(new java.util.Date(System.currentTimeMillis() - 60_000));
        String token = JwtTestSupport.sign(key1, JWSAlgorithm.RS256, claims);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void shouldRejectFutureNotBefore() {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300));
        com.nimbusds.jwt.JWTClaimsSet.Builder claims = JwtTestSupport.userClaims(ISSUER)
                .notBeforeTime(new java.util.Date(System.currentTimeMillis() + 600_000));
        String token = JwtTestSupport.sign(key1, JWSAlgorithm.RS256, claims);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void shouldRejectAudienceMismatch() {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300));
        com.nimbusds.jwt.JWTClaimsSet.Builder claims = JwtTestSupport.userClaims(ISSUER)
                .audience(List.of("other-service"));
        String token = JwtTestSupport.sign(key1, JWSAlgorithm.RS256, claims);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void shouldRejectMissingRequiredClaim() throws Exception {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300));
        // 手工构造缺少 client_id 的声明集合
        Map<String, Object> claimsMap = userClaimsMap();
        claimsMap.remove("client_id");
        String token = signClaims(claimsMap);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void shouldRejectMissingExpiryClaim() throws Exception {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300));
        Map<String, Object> claimsMap = userClaimsMap();
        claimsMap.remove("exp");
        String token = signClaims(claimsMap);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void shouldRejectMissingNotBeforeClaim() throws Exception {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300));
        Map<String, Object> claimsMap = userClaimsMap();
        claimsMap.remove("nbf");
        String token = signClaims(claimsMap);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void shouldRejectMissingIssuedAtClaim() throws Exception {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300));
        Map<String, Object> claimsMap = userClaimsMap();
        claimsMap.remove("iat");
        String token = signClaims(claimsMap);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void shouldRejectFutureIssuedAtBeyondClockSkew() {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300));
        long now = System.currentTimeMillis();
        com.nimbusds.jwt.JWTClaimsSet.Builder claims = JwtTestSupport.userClaims(ISSUER)
                .issueTime(new java.util.Date(now + 600_000))
                .notBeforeTime(new java.util.Date(now))
                .expirationTime(new java.util.Date(now + 1_200_000));
        String token = JwtTestSupport.sign(key1, JWSAlgorithm.RS256, claims);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void shouldAcceptOlderButUnexpiredIssuedAt() {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300));
        long now = System.currentTimeMillis();
        com.nimbusds.jwt.JWTClaimsSet.Builder claims = JwtTestSupport.userClaims(ISSUER)
                .issueTime(new java.util.Date(now - 120_000))
                .notBeforeTime(new java.util.Date(now - 120_000))
                .expirationTime(new java.util.Date(now + 300_000));
        String token = JwtTestSupport.sign(key1, JWSAlgorithm.RS256, claims);
        assertThat(decoder.decode(token)).isNotNull();
    }

    @Test
    void shouldRejectSystemPrincipalTypeClaim() {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300));
        com.nimbusds.jwt.JWTClaimsSet.Builder claims = JwtTestSupport.userClaims(ISSUER)
                .claim("principal_type", "system");
        String token = JwtTestSupport.sign(key1, JWSAlgorithm.RS256, claims);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    private Map<String, Object> userClaimsMap() {
        long nowSec = System.currentTimeMillis() / 1000;
        Map<String, Object> claimsMap = new java.util.LinkedHashMap<>();
        claimsMap.put("iss", ISSUER);
        claimsMap.put("sub", "sub-abc");
        claimsMap.put("aud", List.of(AUDIENCE));
        claimsMap.put("iat", nowSec);
        claimsMap.put("nbf", nowSec);
        claimsMap.put("exp", nowSec + 300);
        claimsMap.put("principal_type", "user");
        claimsMap.put("uid", 1001);
        claimsMap.put("display_name", "张三");
        claimsMap.put("tenant_id", 10);
        claimsMap.put("legal_entity_id", 20);
        claimsMap.put("client_id", "erp-web");
        return claimsMap;
    }

    private String signClaims(Map<String, Object> claimsMap) throws Exception {
        com.nimbusds.jwt.JWTClaimsSet claims = com.nimbusds.jwt.JWTClaimsSet.parse(claimsMap);
        return JwtTestSupport.sign(key1, JWSAlgorithm.RS256, claims);
    }

    @Test
    void shouldRejectClientTokenCarryingUid() {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300));
        com.nimbusds.jwt.JWTClaimsSet.Builder claims = JwtTestSupport.userClaims(ISSUER)
                .claim("principal_type", "client");
        String token = JwtTestSupport.sign(key1, JWSAlgorithm.RS256, claims);
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtValidationException.class);
    }

    @Test
    void shouldRejectNonIntegralOrOutOfRangeNumericClaimsAtDecode() throws Exception {
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(registry(300));
        Map<String, Object> invalidValues = new java.util.LinkedHashMap<>();
        invalidValues.put("fraction", 1.5d);
        invalidValues.put("integralDouble", 1001.0d);
        invalidValues.put("hugeDouble", 1e20d);
        invalidValues.put("overLong", new java.math.BigInteger("9223372036854775808"));
        invalidValues.put("wrapBigInteger", java.math.BigInteger.ONE.shiftLeft(64).add(java.math.BigInteger.TEN));
        invalidValues.put("zero", 0);
        invalidValues.put("negative", -1);
        for (Map.Entry<String, Object> entry : invalidValues.entrySet()) {
            for (String claim : List.of("uid", "tenant_id", "legal_entity_id")) {
                Map<String, Object> claimsMap = userClaimsMap();
                claimsMap.put(claim, entry.getValue());
                String token = signClaims(claimsMap);
                assertThatThrownBy(() -> decoder.decode(token))
                        .as("%s=%s", claim, entry.getKey())
                        .isInstanceOf(JwtException.class);
            }
            Map<String, Object> authorizedClaims = userClaimsMap();
            authorizedClaims.put("authorized_tenant_ids", List.of(entry.getValue()));
            String token = signClaims(authorizedClaims);
            assertThatThrownBy(() -> decoder.decode(token))
                    .as("authorized_tenant_ids=[%s]", entry.getKey())
                    .isInstanceOf(JwtException.class);
        }
    }

    @Test
    void shouldRefreshJwkOnUnknownKidAndSupportRotation() throws Exception {
        TrustedIssuerRegistry trusted = registry(300, 60);
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(trusted);
        // 初始仅发布 k1；k2 令牌应触发未知 kid 刷新并失败
        String token2 = JwtTestSupport.sign(key2, JWSAlgorithm.RS256, JwtTestSupport.userClaims(ISSUER));
        assertThatThrownBy(() -> decoder.decode(token2)).isInstanceOf(JwtException.class);
        // 发布 k2 后轮换生效：等待限频窗口后重新刷新
        jwksServer.publish(key1, key2);
        Thread.sleep(400);
        assertThat(decoder.decode(token2)).isNotNull();
        // k3 永不发布：刷新失败必须拒绝，不得沿用未验证声明
        JwtTestSupport.TestKey key3 = JwtTestSupport.TestKey.generate("k3");
        String token3 = JwtTestSupport.sign(key3, JWSAlgorithm.RS256, JwtTestSupport.userClaims(ISSUER));
        assertThatThrownBy(() -> decoder.decode(token3)).isInstanceOf(JwtException.class);
    }

    @Test
    void shouldFailClosedWhenJwksUnavailable() {
        // JWKS 地址不可达时必须拒绝认证，不得降级为不验签
        TrustedIssuerRegistry trusted = registry(300, 60, "http://127.0.0.1:1/jwks");
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(trusted);
        String token = JwtTestSupport.sign(key1, JWSAlgorithm.RS256, JwtTestSupport.userClaims(ISSUER));
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }

    @Test
    void shouldThrottleRepeatedUnknownKidRefresh() throws Exception {
        // 限频窗口 10 秒：窗口内第二次未知 kid 刷新直接拒绝
        TrustedIssuerRegistry trusted = registry(10_000, 60);
        MultiIssuerJwtDecoder decoder = new MultiIssuerJwtDecoder(trusted);
        JwtTestSupport.TestKey unknown = JwtTestSupport.TestKey.generate("unknown-kid");
        String token = JwtTestSupport.sign(unknown, JWSAlgorithm.RS256, JwtTestSupport.userClaims(ISSUER));
        // 第一次触发刷新（服务端没有该 kid）失败
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
        // 第二次应被限频，同样拒绝且不发起网络请求
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
    }
}
