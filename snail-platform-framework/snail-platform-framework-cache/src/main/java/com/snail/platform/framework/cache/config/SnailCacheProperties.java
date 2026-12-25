package com.snail.platform.framework.cache.config;

import com.snail.platform.framework.cache.CacheConfigurationException;
import com.snail.platform.framework.cache.internal.CacheManagerSettings;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code snail.cache} 外部配置，绑定后由自动装配一次性校验。
 *
 * <p>默认启用本地 Caffeine；只有显式 provider=redis 才装配 Redis，不自动探测或回退。</p>
 */
@ConfigurationProperties(prefix = "snail.cache")
public class SnailCacheProperties {

    /** 是否创建缓存管理器及相关观测 Bean；false 时不注册缓存设施。 */
    private boolean enabled = true;
    /** 提供者名称，只允许 local 或 redis。 */
    private String provider = "local";
    /** 全局 key 前缀；最终物理 key 还包含模块、命名空间、缓存、版本与租户段。 */
    private String keyPrefix = "snail:cache";
    /** 未在 CacheSpec 显式设置时使用的默认 TTL。 */
    private Duration defaultTtl = Duration.ofMinutes(30);
    /** 未显式设置容量时的默认本地最大条目数。 */
    private int maximumSize = 10_000;
    /** 是否启用 Caffeine 命中、加载和容量淘汰统计。 */
    private boolean statistics = false;
    /** Redis 单次操作等待上限。 */
    private Duration operationTimeout = Duration.ofSeconds(1);

    /** @return 是否启用缓存自动装配 */
    public boolean isEnabled() { return enabled; }
    /** @param enabled 是否启用 */
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    /** @return 提供者名称 */
    public String getProvider() { return provider; }
    /** @param provider local 或 redis */
    public void setProvider(String provider) { this.provider = provider; }
    /** @return 全局物理 key 前缀 */
    public String getKeyPrefix() { return keyPrefix; }
    /** @param keyPrefix 全局物理 key 前缀 */
    public void setKeyPrefix(String keyPrefix) { this.keyPrefix = keyPrefix; }
    /** @return 默认 TTL */
    public Duration getDefaultTtl() { return defaultTtl; }
    /** @param defaultTtl 默认 TTL */
    public void setDefaultTtl(Duration defaultTtl) { this.defaultTtl = defaultTtl; }
    /** @return 默认本地容量 */
    public int getMaximumSize() { return maximumSize; }
    /** @param maximumSize 默认本地容量 */
    public void setMaximumSize(int maximumSize) { this.maximumSize = maximumSize; }
    /** @return 是否记录 Caffeine 统计 */
    public boolean isStatistics() { return statistics; }
    /** @param statistics 是否记录 Caffeine 统计 */
    public void setStatistics(boolean statistics) { this.statistics = statistics; }
    /** @return Redis 操作超时 */
    public Duration getOperationTimeout() { return operationTimeout; }
    /** @param operationTimeout Redis 操作超时 */
    public void setOperationTimeout(Duration operationTimeout) { this.operationTimeout = operationTimeout; }

    /**
     * 校验配置并冻结成管理器默认值。
     *
     * @return 已校验默认值
     * @throws CacheConfigurationException 提供者未知或数值非法
     */
    public CacheManagerSettings toSettings() {
        String normalized = provider == null ? "" : provider.trim().toLowerCase(java.util.Locale.ROOT);
        if (!"local".equals(normalized) && !"redis".equals(normalized)) {
            throw new CacheConfigurationException(
                    new IllegalArgumentException("snail.cache.provider must be local or redis"));
        }
        try {
            return new CacheManagerSettings(keyPrefix, defaultTtl, maximumSize, statistics, operationTimeout);
        } catch (RuntimeException ex) {
            throw new CacheConfigurationException(ex);
        }
    }

    /**
     * 提供规范化 provider，避免配置中的大小写或空白变成额外路由。
     *
     * @return local 或 redis
     */
    public String normalizedProvider() {
        toSettings();
        return provider == null ? "" : provider.trim().toLowerCase(java.util.Locale.ROOT);
    }
}
