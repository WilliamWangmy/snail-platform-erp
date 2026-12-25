package com.snail.platform.framework.cache.internal;

import java.time.Duration;
import java.util.regex.Pattern;

/**
 * 管理器级不可变默认配置与校验规则。
 *
 * @param keyPrefix 全局 Redis 物理前缀，不包含业务租户或值
 * @param defaultTtl 未指定时使用的 TTL
 * @param defaultMaximumSize 未指定时使用的本地容量
 * @param statistics 是否开启 Caffeine 统计
 * @param operationTimeout Redis 每项操作的硬等待上限
 */
public record CacheManagerSettings(String keyPrefix, Duration defaultTtl, int defaultMaximumSize,
                                   boolean statistics, Duration operationTimeout) {

    /** 前缀限制在安全字符和合理长度，避免注入控制字符及无限物理 key。 */
    private static final Pattern PREFIX = Pattern.compile("[a-z0-9][a-z0-9:_-]{0,95}");
    /** TTL 上限一年，避免 Duration.toNanos 溢出与永不过期语义。 */
    private static final Duration MAX_TTL = Duration.ofDays(365);

    /** 校验所有默认值，非法配置在启动期失败而不是访问时才发现。 */
    public CacheManagerSettings {
        if (keyPrefix == null || !PREFIX.matcher(keyPrefix).matches()) {
            throw new IllegalArgumentException("invalid cache keyPrefix");
        }
        if (defaultTtl == null || defaultTtl.isZero() || defaultTtl.isNegative() || defaultTtl.compareTo(MAX_TTL) > 0) {
            throw new IllegalArgumentException("defaultTtl must be positive and at most 365 days");
        }
        if (defaultMaximumSize <= 0) {
            throw new IllegalArgumentException("defaultMaximumSize must be positive");
        }
        if (operationTimeout == null || operationTimeout.isZero() || operationTimeout.isNegative()) {
            throw new IllegalArgumentException("operationTimeout must be positive");
        }
    }
}
