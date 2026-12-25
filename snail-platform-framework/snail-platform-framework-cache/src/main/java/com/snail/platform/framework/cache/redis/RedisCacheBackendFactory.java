package com.snail.platform.framework.cache.redis;

import com.snail.platform.framework.cache.internal.CacheBackend;
import com.snail.platform.framework.cache.internal.CacheBackendFactory;
import com.snail.platform.framework.cache.internal.CacheHealth;
import java.util.Objects;

/**
 * Redis 提供者工厂；所有逻辑缓存共享受容器管理的客户端，后端本身无状态。
 */
public final class RedisCacheBackendFactory implements CacheBackendFactory {

    /** 受控 Redisson 反射网关。 */
    private final RedissonCacheGateway gateway;

    /**
     * @param gateway 已解析的 Redisson 网关
     */
    public RedisCacheBackendFactory(RedissonCacheGateway gateway) {
        this.gateway = Objects.requireNonNull(gateway, "gateway");
    }

    /** {@inheritDoc} */
    @Override
    public String provider() {
        return "redis";
    }

    /** {@inheritDoc} */
    @Override
    public CacheBackend create(String cachePrefix) {
        return new RedisCacheBackend(gateway);
    }

    /** {@inheritDoc} */
    @Override
    public CacheHealth health() {
        return new CacheHealth(gateway.ping(), provider());
    }
}
