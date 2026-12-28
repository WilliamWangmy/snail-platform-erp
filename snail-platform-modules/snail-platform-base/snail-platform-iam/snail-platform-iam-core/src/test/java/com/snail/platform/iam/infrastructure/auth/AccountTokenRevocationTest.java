package com.snail.platform.iam.infrastructure.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.snail.platform.iam.config.IamProperties;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * 账号级访问令牌吊销存储与判定测试。
 */
class AccountTokenRevocationTest {

    private AccountTokenRevocationStore store() {
        return new AccountTokenRevocationStore(null, new IamProperties());
    }

    private Jwt token(long tenantId, long accountId, Instant issuedAt) {
        return Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .claim("uid", accountId)
                .claim("tenant_id", tenantId)
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plusSeconds(600))
                .build();
    }

    @Test
    void shouldRevokeTokensIssuedAtOrBeforeRevocationTime() {
        AccountTokenRevocationStore store = store();
        AccountTokenRevocationChecker checker = new AccountTokenRevocationChecker(store);
        Instant issuedAt = Instant.parse("2026-12-28T10:00:00Z");
        Instant revokedAt = Instant.parse("2026-12-28T10:01:00Z");
        assertThat(checker.isRevoked(token(10L, 1001L, issuedAt))).isFalse();

        store.revokeAccountTokens(10L, 1001L, revokedAt);

        assertThat(checker.isRevoked(token(10L, 1001L, issuedAt))).isTrue();
        assertThat(checker.isRevoked(token(10L, 1001L, revokedAt))).isTrue();
        assertThat(checker.isRevoked(token(10L, 1001L, revokedAt.plusSeconds(1)))).isFalse();
        assertThat(checker.isRevoked(token(10L, 1002L, issuedAt))).isFalse();
        assertThat(checker.isRevoked(token(11L, 1001L, issuedAt))).isFalse();
    }

    @Test
    void shouldIgnoreTokensWithoutAccountIdentity() {
        AccountTokenRevocationChecker checker = new AccountTokenRevocationChecker(store());
        Jwt clientToken = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .claim("tenant_id", 10L)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(600))
                .build();
        assertThat(checker.isRevoked(clientToken)).isFalse();
    }
}
