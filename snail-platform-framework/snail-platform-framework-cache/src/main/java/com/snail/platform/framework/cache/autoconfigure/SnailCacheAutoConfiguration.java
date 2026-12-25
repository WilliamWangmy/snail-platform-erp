package com.snail.platform.framework.cache.autoconfigure;

import com.snail.platform.framework.cache.CacheConfigurationException;
import com.snail.platform.framework.cache.SnailCacheManager;
import com.snail.platform.framework.cache.config.SnailCacheProperties;
import com.snail.platform.framework.cache.internal.CacheManagerInternal;
import com.snail.platform.framework.cache.internal.CacheManagerSettings;
import com.snail.platform.framework.cache.internal.DefaultSnailCacheManager;
import com.snail.platform.framework.cache.redis.RedissonCacheGateway;
import com.snail.platform.framework.cache.redis.RedisCacheBackendFactory;
import com.snail.platform.framework.core.clock.SnailClock;
import com.snail.platform.framework.core.clock.SystemSnailClock;
import java.util.Map;
import java.util.Random;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;

/**
 * 缓存主自动配置：按显式 provider 创建本地或 Redis 管理器，允许业务覆盖。
 *
 * <p>provider=redis 时缺少依赖、客户端 Bean 或存在多个候选都会在启动期失败，
 * 从不静默回退到本地。未声明 SnailClock 时使用框架统一系统时钟。</p>
 */
@AutoConfiguration
@EnableConfigurationProperties(SnailCacheProperties.class)
@ConditionalOnProperty(prefix = "snail.cache", name = "enabled", havingValue = "true", matchIfMissing = true)
public class SnailCacheAutoConfiguration {

    /**
     * 创建默认缓存管理器；用户已定义同类型 Bean 时整体退让。
     *
     * @param properties 外部配置
     * @param context 用于查找用户提供的 RedissonClient
     * @param clocks 可选统一时钟
     * @return 公开缓存管理器
     */
    @Bean
    @ConditionalOnMissingBean(SnailCacheManager.class)
    public SnailCacheManager snailCacheManager(SnailCacheProperties properties, ApplicationContext context,
                                               ObjectProvider<SnailClock> clocks) {
        CacheManagerSettings settings = properties.toSettings();
        String provider = properties.normalizedProvider();
        SnailClock clock = clocks.getIfAvailable(() -> SystemSnailClock.INSTANCE);
        if ("local".equals(provider)) {
            return DefaultSnailCacheManager.local(settings, clock, new Random());
        }
        return redisManager(context, settings, clock);
    }

    /** 显式解析 Redisson 客户端，所有缺失条件均转换为明确的启动异常。 */
    private SnailCacheManager redisManager(ApplicationContext context, CacheManagerSettings settings,
                                            SnailClock clock) {
        Class<?> clientType;
        try {
            clientType = Class.forName("org.redisson.api.RedissonClient");
        } catch (ClassNotFoundException ex) {
            throw new CacheConfigurationException(
                    new IllegalStateException("snail.cache.provider=redis requires Redisson on the classpath"));
        }
        Map<String, ?> candidates = context.getBeansOfType(clientType);
        if (candidates.isEmpty()) {
            throw new CacheConfigurationException(
                    new IllegalStateException("snail.cache.provider=redis requires a RedissonClient bean"));
        }
        if (candidates.size() > 1) {
            throw new CacheConfigurationException(
                    new IllegalStateException("snail.cache.provider=redis requires exactly one RedissonClient bean"));
        }
        Object client = candidates.values().iterator().next();
        RedissonCacheGateway gateway = new RedissonCacheGateway(client, settings.operationTimeout());
        return new DefaultSnailCacheManager(
                new RedisCacheBackendFactory(gateway), settings, clock, new Random());
    }
}
