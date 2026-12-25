package com.snail.platform.framework.cache.redis;

import com.snail.platform.framework.cache.internal.CacheBackend;
import com.snail.platform.framework.cache.internal.CacheEntry;
import com.snail.platform.framework.cache.internal.CacheHealth;
import java.time.Duration;
import java.util.Objects;

/**
 * Redis 后端仅保存受控信封并委托窄网关；不扫描、不估算全局条目数。
 */
public final class RedisCacheBackend implements CacheBackend {

    /** 共享的 Redisson 反射网关。 */
    private final RedissonCacheGateway gateway;

    /**
     * @param gateway 已校验的 Redisson 网关
     */
    public RedisCacheBackend(RedissonCacheGateway gateway) {
        this.gateway = Objects.requireNonNull(gateway, "gateway");
    }

    /** {@inheritDoc} */
    @Override
    public CacheEntry get(String physicalKey) {
        byte[] envelope = gateway.get(physicalKey);
        return envelope == null ? null : CacheEnvelope.decode(envelope);
    }

    /** {@inheritDoc} */
    @Override
    public void put(String physicalKey, CacheEntry entry, Duration ttl) {
        gateway.put(physicalKey, CacheEnvelope.encode(entry), ttl);
    }

    /** {@inheritDoc} */
    @Override
    public boolean evict(String physicalKey) {
        return gateway.evict(physicalKey);
    }

    /** {@inheritDoc} */
    @Override
    public CacheHealth health() {
        return new CacheHealth(gateway.ping(), "redis");
    }
}
