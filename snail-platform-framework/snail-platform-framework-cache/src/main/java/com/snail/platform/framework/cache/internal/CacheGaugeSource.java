package com.snail.platform.framework.cache.internal;

/**
 * 单个逻辑缓存的低基数指标源，由 Micrometer 适配器注册 gauge。
 */
public interface CacheGaugeSource {

    /** @return 提供者名称 */
    String provider();

    /** @return 业务模块 */
    String module();

    /** @return 逻辑缓存名 */
    String cacheName();

    /** @return 实例条目估计数 */
    long estimatedSize();

    /** @return 容量淘汰累计数 */
    long sizeEvictionCount();

    /** @return 实例是否已关闭 */
    boolean closed();
}
