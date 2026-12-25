package com.snail.platform.framework.cache;

/**
 * 缓存实例与管理器契约；调用方不需要接触 Caffeine、Redisson 等实现类型。
 */
public interface SnailCacheManager extends AutoCloseable {

    /**
     * 按范围和规格取得逻辑缓存；同身份同规格复用实例，不同规格明确失败。
     *
     * @param scope 模块、命名空间与租户隔离范围
     * @param spec 稳定的缓存规格
     * @return 可并发使用的逻辑缓存
     */
    SnailCache getCache(CacheScope scope, CacheSpec spec);

    /** 关闭管理器拥有的本地资源，不关闭由外部容器管理的 Redis 客户端。 */
    @Override
    void close();
}
