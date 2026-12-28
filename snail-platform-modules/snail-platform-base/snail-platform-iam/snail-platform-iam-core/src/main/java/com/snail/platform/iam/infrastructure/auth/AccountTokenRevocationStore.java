package com.snail.platform.iam.infrastructure.auth;

import com.snail.platform.iam.config.IamProperties;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 账号级访问令牌吊销时间存储。
 *
 * <p>以租户与账号标识记录“不晚于该时刻签发的令牌已吊销”。优先使用 Redis 并在最大令牌
 * 有效期加宽限后自动过期；无 Redis 时降级为本机内存（多实例部署必须配置 Redis）。</p>
 */
@Component
public class AccountTokenRevocationStore {

    /** Redis 键前缀。 */
    private static final String KEY_PREFIX = "iam:token-revoked:";
    /** 超过最大令牌有效期后的标记保留宽限秒数。 */
    private static final long EXPIRY_GRACE_SECONDS = 300L;

    /** Redis 模板，可缺省。 */
    private final ObjectProvider<StringRedisTemplate> redisTemplates;
    /** IAM 配置，用于计算最大令牌有效期。 */
    private final IamProperties properties;
    /** 无 Redis 时的本机降级存储。 */
    private final ConcurrentHashMap<String, LocalRevocation> localRevocations = new ConcurrentHashMap<>();

    /**
     * 创建吊销存储。
     *
     * @param redisTemplates Redis 模板提供者
     * @param properties IAM 配置
     */
    public AccountTokenRevocationStore(ObjectProvider<StringRedisTemplate> redisTemplates, IamProperties properties) {
        this.redisTemplates = redisTemplates;
        this.properties = properties;
    }

    /**
     * 吊销账号在指定时刻之前签发的访问令牌。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @param revokedBefore 吊销生效时刻，空时取当前时刻
     */
    public void revokeAccountTokens(long tenantId, long accountId, Instant revokedBefore) {
        String key = key(tenantId, accountId);
        Instant effective = revokedBefore == null ? Instant.now() : revokedBefore;
        long ttlSeconds = revocationTtlSeconds();
        StringRedisTemplate redis = redis();
        if (redis != null) {
            redis.opsForValue().set(key, Long.toString(effective.toEpochMilli()), Duration.ofSeconds(ttlSeconds));
            return;
        }
        long expiresAt = System.currentTimeMillis() + ttlSeconds * 1000L;
        localRevocations.merge(key, new LocalRevocation(effective, expiresAt), (existing, candidate) ->
                candidate.revokedBefore().isAfter(existing.revokedBefore()) ? candidate : existing);
    }

    /**
     * 查询账号令牌吊销时间。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @return 吊销生效时刻；无有效标记时返回 null
     */
    public Instant findRevokedBefore(long tenantId, long accountId) {
        String key = key(tenantId, accountId);
        StringRedisTemplate redis = redis();
        if (redis != null) {
            String value = redis.opsForValue().get(key);
            return value == null ? null : Instant.ofEpochMilli(Long.parseLong(value));
        }
        LocalRevocation local = localRevocations.get(key);
        if (local == null) {
            return null;
        }
        if (local.expiresAt() <= System.currentTimeMillis()) {
            localRevocations.remove(key, local);
            return null;
        }
        return local.revokedBefore();
    }

    /** 解析可用的 Redis 模板；无 Redis 时返回 null 走本机降级。 */
    private StringRedisTemplate redis() {
        return redisTemplates == null ? null : redisTemplates.getIfAvailable();
    }

    /** 计算吊销标记保留秒数，覆盖配置中所有令牌有效期并留出宽限。 */
    private long revocationTtlSeconds() {
        long maxTokenTtl = Math.max(properties.getToken().getAccessTtlSeconds(),
                properties.getToken().getRestrictedAccessTtlSeconds());
        maxTokenTtl = Math.max(maxTokenTtl, properties.getAuth().getAccessTokenLifetimeSeconds());
        return Math.max(maxTokenTtl, 60L) + EXPIRY_GRACE_SECONDS;
    }

    /** 生成账号吊销标记键。 */
    private String key(long tenantId, long accountId) {
        return KEY_PREFIX + tenantId + ":" + accountId;
    }

    /** 本机降级存储项。 */
    private record LocalRevocation(Instant revokedBefore, long expiresAt) {
    }
}
