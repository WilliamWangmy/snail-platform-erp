package com.snail.platform.framework.cache;

import java.util.function.Supplier;

/**
 * 单个逻辑缓存的租户安全、版本化访问契约。
 *
 * <p>实现类型不进入公开签名，调用方只依赖本接口、{@link CacheKey} 与 {@link CacheSpec}。</p>
 */
public interface SnailCache {

    /** @return 缓存逻辑名 */
    String name();

    /** @return 缓存版本 */
    String version();

    /**
     * 读取缓存并区分未命中与已缓存空值。
     *
     * @param key 业务逻辑 key
     * @param type 期望的非空业务值类型
     * @param <T> 值类型
     * @return 三态结果
     */
    <T> CacheLookup<T> get(CacheKey key, Class<T> type);

    /**
     * 显式写入非空业务值。值为 {@code null} 时按空值策略写入哨兵或移除旧值。
     *
     * @param key 业务逻辑 key
     * @param value 业务值，可为 {@code null}
     * @param <T> 值类型
     */
    <T> void put(CacheKey key, T value);

    /**
     * 精确失效当前逻辑缓存的 key；不使用全库扫描或批量清空。
     *
     * @param key 业务逻辑 key
     * @return 后端是否报告删除了存在的条目
     */
    boolean evict(CacheKey key);

    /**
     * 存在活动事务时仅在提交成功后失效，回滚不执行；无事务时立即失效且不开启事务。
     * 提交后回调中的失效失败只记录观测，不向已提交业务抛出。
     *
     * @param key 业务逻辑 key
     */
    void evictAfterCommit(CacheKey key);

    /**
     * 回源读取：进程内同一实例、同一租户和同一物理 key 合并并发回源；
     * 主回源异常共享给同批等待者，等待超时不会重复启动 loader。
     *
     * @param key 业务逻辑 key
     * @param type 期望值类型
     * @param loader 回源方法；只允许主回源者调用
     * @param <T> 值类型
     * @return 非空业务值；业务允许空值时仍返回 {@code null}
     */
    <T> T getOrLoad(CacheKey key, Class<T> type, Supplier<? extends T> loader);
}
