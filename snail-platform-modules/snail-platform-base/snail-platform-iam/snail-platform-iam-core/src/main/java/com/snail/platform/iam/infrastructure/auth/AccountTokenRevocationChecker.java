package com.snail.platform.iam.infrastructure.auth;

import com.snail.platform.framework.security.SnailIntegralNumbers;
import com.snail.platform.framework.security.jwt.TokenRevocationChecker;
import java.time.Instant;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * 账号令牌吊销判定：按令牌中的租户与 uid 查询账号吊销时间。
 *
 * <p>仅使用冻结 JWT 契约内已有声明；无 uid 的客户端令牌不参与账号级吊销。</p>
 */
@Component
public class AccountTokenRevocationChecker implements TokenRevocationChecker {

    /** 吊销时间存储。 */
    private final AccountTokenRevocationStore store;

    /**
     * 创建吊销判定器。
     *
     * @param store 吊销时间存储
     */
    public AccountTokenRevocationChecker(AccountTokenRevocationStore store) {
        this.store = store;
    }

    @Override
    public boolean isRevoked(Jwt jwt) {
        Long accountId = SnailIntegralNumbers.toLong(jwt.getClaim("uid"));
        Long tenantId = SnailIntegralNumbers.toLong(jwt.getClaim("tenant_id"));
        Instant issuedAt = jwt.getIssuedAt();
        if (accountId == null || accountId <= 0 || tenantId == null || tenantId <= 0 || issuedAt == null) {
            return false;
        }
        Instant revokedBefore = store.findRevokedBefore(tenantId, accountId);
        return revokedBefore != null && !issuedAt.isAfter(revokedBefore);
    }
}
