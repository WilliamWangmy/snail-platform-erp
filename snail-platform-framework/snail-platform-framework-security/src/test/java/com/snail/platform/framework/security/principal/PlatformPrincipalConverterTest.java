package com.snail.platform.framework.security.principal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

/**
 * 已验签 Jwt 到平台主体转换测试。
 */
class PlatformPrincipalConverterTest {

    private final PlatformPrincipalConverter converter = new PlatformPrincipalConverter();

    private Map<String, Object> userClaims() {
        Map<String, Object> claims = new HashMap<>();
        claims.put("iss", "https://iam.example.com");
        claims.put("sub", "sub-abc");
        claims.put("aud", List.of("erp-platform"));
        claims.put("principal_type", "user");
        claims.put("uid", 1001);
        claims.put("display_name", " 张三 ");
        claims.put("tenant_id", 10);
        claims.put("legal_entity_id", 20);
        claims.put("client_id", "erp-web");
        claims.put("permissions", List.of("order.read", "order.write"));
        claims.put("authorized_tenant_ids", List.of(30, 31));
        return claims;
    }

    private Jwt jwt(Map<String, Object> claims) {
        return new Jwt("token-value", Instant.now(), Instant.now().plusSeconds(300),
                Map.of("alg", "RS256", "kid", "k1"), claims);
    }

    @Test
    void shouldConvertUserTokenClaims() {
        PlatformAuthentication authentication = converter.convert(jwt(userClaims()));
        PlatformPrincipal principal = authentication.platformPrincipal();
        assertThat(principal.principalType()).isEqualTo(PrincipalType.USER);
        assertThat(principal.userId()).isEqualTo(1001L);
        assertThat(principal.displayName()).isEqualTo("张三");
        assertThat(principal.tenantId()).isEqualTo(10L);
        assertThat(principal.legalEntityId()).isEqualTo(20L);
        assertThat(principal.clientId()).isEqualTo("erp-web");
        assertThat(principal.permissions()).containsExactlyInAnyOrder("order.read", "order.write");
        assertThat(principal.authorizedTenantIds()).containsExactlyInAnyOrder(30L, 31L);
        assertThat(authentication.isAuthenticated()).isTrue();
        assertThat(authentication.getName()).isEqualTo("张三");
    }

    @Test
    void shouldConvertClientTokenWithoutUidAndDisplayName() {
        Map<String, Object> claims = userClaims();
        claims.remove("uid");
        claims.remove("display_name");
        claims.put("principal_type", "client");
        PlatformPrincipal principal = converter.convert(jwt(claims)).platformPrincipal();
        assertThat(principal.principalType()).isEqualTo(PrincipalType.CLIENT);
        assertThat(principal.userId()).isNull();
        assertThat(principal.displayName()).isNull();
    }

    @Test
    void shouldRejectClientTokenCarryingUid() {
        Map<String, Object> claims = userClaims();
        claims.put("principal_type", "client");
        assertThatThrownBy(() -> converter.convert(jwt(claims)))
                .isInstanceOf(InvalidBearerTokenException.class);
    }

    @Test
    void shouldRejectUserTokenWithoutDisplayName() {
        Map<String, Object> claims = userClaims();
        claims.remove("display_name");
        assertThatThrownBy(() -> converter.convert(jwt(claims)))
                .isInstanceOf(InvalidBearerTokenException.class);
    }

    @Test
    void shouldRejectNonIntegralUid() {
        Map<String, Object> claims = userClaims();
        claims.put("uid", 1001.5);
        assertThatThrownBy(() -> converter.convert(jwt(claims)))
                .isInstanceOf(InvalidBearerTokenException.class);
    }

    @Test
    void shouldRejectMissingTenantId() {
        Map<String, Object> claims = userClaims();
        claims.remove("tenant_id");
        assertThatThrownBy(() -> converter.convert(jwt(claims)))
                .isInstanceOf(InvalidBearerTokenException.class);
    }

    @Test
    void shouldRejectNegativeLegalEntityId() {
        Map<String, Object> claims = userClaims();
        claims.put("legal_entity_id", 0);
        assertThatThrownBy(() -> converter.convert(jwt(claims)))
                .isInstanceOf(InvalidBearerTokenException.class);
    }

    @Test
    void shouldRejectUnknownPrincipalType() {
        Map<String, Object> claims = userClaims();
        claims.put("principal_type", "admin");
        assertThatThrownBy(() -> converter.convert(jwt(claims)))
                .isInstanceOf(InvalidBearerTokenException.class);
    }

    @Test
    void shouldRejectSystemPrincipalTypeClaim() {
        Map<String, Object> claims = userClaims();
        claims.put("principal_type", "system");
        assertThatThrownBy(() -> converter.convert(jwt(claims)))
                .isInstanceOf(InvalidBearerTokenException.class);
    }
}
