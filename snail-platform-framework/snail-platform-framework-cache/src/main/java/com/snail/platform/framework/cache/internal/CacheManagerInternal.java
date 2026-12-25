package com.snail.platform.framework.cache.internal;

/**
 * 自动装配需要的非公开能力，不进入业务可依赖的公开缓存契约。
 */
public interface CacheManagerInternal {

    /**
     * 安装后立即为现有缓存注册 gauge，之后新建缓存也自动注册。
     *
     * @param sink 观测出口
     */
    void addMetricsSink(CacheMetrics sink);

    /** @return 提供者级健康快照 */
    CacheHealth health();
}
