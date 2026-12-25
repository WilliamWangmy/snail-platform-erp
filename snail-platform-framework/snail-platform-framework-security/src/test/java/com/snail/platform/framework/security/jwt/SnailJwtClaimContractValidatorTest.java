package com.snail.platform.framework.security.jwt;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigInteger;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * 平台声明契约校验器的数值声明边界测试。
 */
class SnailJwtClaimContractValidatorTest {

    private final SnailJwtClaimContractValidator validator =
            new SnailJwtClaimContractValidator(List.of("erp-platform"));

    private Map<String, Object> validClaims() {
        Map<String, Object> claims = new HashMap<>();
        claims.put("iss", "https://iam.example.com");
        claims.put("sub", "sub-abc");
        claims.put("aud", List.of("erp-platform"));
        claims.put("principal_type", "user");
        claims.put("uid", 1001);
        claims.put("display_name", "张三");
        claims.put("tenant_id", 10);
        claims.put("legal_entity_id", 20);
        claims.put("client_id", "erp-web");
        return claims;
    }

    private Jwt jwt(Map<String, Object> claims) {
        return new Jwt("token-value", Instant.now(), Instant.now().plusSeconds(300),
                Map.of("alg", "RS256", "kid", "k1"), claims);
    }

    /** 非整数类型、非法浮点、越界或非正数：不得作为正整数声明放行。 */
    private static List<Object> invalidIntegralValues() {
        return List.of(
                1.5d,
                1001.0d,
                1001.0f,
                Double.NaN,
                Double.POSITIVE_INFINITY,
                Double.NEGATIVE_INFINITY,
                Float.NaN,
                Float.POSITIVE_INFINITY,
                Float.NEGATIVE_INFINITY,
                1e20d,
                1e20f,
                BigInteger.valueOf(Long.MAX_VALUE).add(BigInteger.ONE),
                BigInteger.ONE.shiftLeft(64).add(BigInteger.TEN),
                0,
                -1,
                Long.MIN_VALUE);
    }

    @Test
    void shouldAcceptValidAndBoundaryPositiveIntegralClaims() {
        assertThat(validator.validate(jwt(validClaims())).hasErrors()).isFalse();
        Map<String, Object> boundary = validClaims();
        boundary.put("uid", Long.MAX_VALUE);
        boundary.put("tenant_id", BigInteger.valueOf(Long.MAX_VALUE));
        boundary.put("legal_entity_id", Long.MAX_VALUE);
        boundary.put("authorized_tenant_ids", List.of(BigInteger.valueOf(Long.MAX_VALUE)));
        assertThat(validator.validate(jwt(boundary)).hasErrors()).isFalse();
    }

    @Test
    void shouldRejectNonIntegralOrOutOfRangeNumericClaims() {
        for (Object value : invalidIntegralValues()) {
            for (String claim : List.of("uid", "tenant_id", "legal_entity_id")) {
                Map<String, Object> claims = validClaims();
                claims.put(claim, value);
                OAuth2TokenValidatorResult result = validator.validate(jwt(claims));
                assertThat(result.hasErrors()).as("%s=%s", claim, value).isTrue();
            }
            Map<String, Object> authorizedClaims = validClaims();
            authorizedClaims.put("authorized_tenant_ids", List.of(value));
            OAuth2TokenValidatorResult result = validator.validate(jwt(authorizedClaims));
            assertThat(result.hasErrors()).as("authorized_tenant_ids=[%s]", value).isTrue();
        }
    }
}
