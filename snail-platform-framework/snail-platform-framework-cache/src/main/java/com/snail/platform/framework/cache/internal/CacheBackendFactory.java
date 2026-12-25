package com.snail.platform.framework.cache.internal;

/**
 * 为每个逻辑缓存创建隔离的访问后端。
 */
public interface CacheBackendFactory {

    /** @return 低基数提供者名称 */
    String provider();

    /**
     * @param cachePrefix 实例的物理 key 前缀，用于隔离不同逻辑缓存
     * @return 新后端
     */
    CacheBackend create(String cachePrefix);

    /** @return 提供者级健康快照 */
    CacheHealth health();

    /** 释放提供者级资源；不得关闭容器拥有的 shared client。 */
    default void close() {
        // 默认提供者没有独立资源。
    }
}
