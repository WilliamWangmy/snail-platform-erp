package com.snail.platform.framework.cache.observe;

import com.snail.platform.framework.cache.SnailCacheManager;
import com.snail.platform.framework.cache.internal.CacheHealth;
import com.snail.platform.framework.cache.internal.CacheManagerInternal;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

/**
 * 缓存健康项：仅报告提供者是否可用及 provider，不触发写操作或泄漏客户端配置。
 */
public final class SnailCacheHealthIndicator implements HealthIndicator {

    /** 当前缓存管理器；默认实现提供有界 Redis 探测。 */
    private final SnailCacheManager manager;

    /**
     * @param manager 缓存管理器
     */
    public SnailCacheHealthIndicator(SnailCacheManager manager) {
        this.manager = manager;
    }

    /** {@inheritDoc} */
    @Override
    public Health health() {
        try {
            if (manager instanceof CacheManagerInternal internal) {
                CacheHealth state = internal.health();
                Health.Builder builder = state.available() ? Health.up() : Health.down();
                return builder.withDetail("provider", state.provider()).build();
            }
            return Health.unknown().withDetail("provider", "custom").build();
        } catch (RuntimeException ex) {
            return Health.down().withDetail("provider", "unknown").build();
        }
    }
}
