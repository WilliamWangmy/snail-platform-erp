package com.snail.platform.framework.cache.internal;

import java.time.Duration;

/**
 * 受控后端 SPI，只接受已经生成好的逻辑条目和物理 key。
 *
 * <p>实现不解析业务对象、不接受任意命令，也不扫描整个键空间。</p>
 */
public interface CacheBackend {

    /** @return 精确 key 的条目，不存在或过期返回 {@code null} */
    CacheEntry get(String physicalKey);

    /** @param ttl 相对写入时刻的存活时间 */
    void put(String physicalKey, CacheEntry entry, Duration ttl);

    /** @return 是否删除实际存在的条目 */
    boolean evict(String physicalKey);

    /** @return 低基数的可用性快照 */
    CacheHealth health();

    /** @return 可准确获取的条目数；不支持无扫描统计时返回负数 */
    default long estimatedSize() {
        return -1;
    }

    /** @return 因容量淘汰的累计条数；无法观测时返回 -1 */
    default long sizeEvictionCount() {
        return -1;
    }

    /** 关闭本后端拥有的资源，不关闭共享 Redis 客户端。 */
    default void close() {
        // 无状态后端无需清理。
    }
}
