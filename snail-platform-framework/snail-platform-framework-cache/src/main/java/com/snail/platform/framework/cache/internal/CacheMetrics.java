package com.snail.platform.framework.cache.internal;

/**
 * 缓存内部低基数观测出口；标签只能来自固定枚举值。
 */
public interface CacheMetrics {

    /** @param operation 固定读/写/失效操作名 */
    default void failure(CacheGaugeSource source, String operation) {
        // 未接入指标时无操作。
    }

    /** 记录真实非空命中。 */
    default void hit(CacheGaugeSource source) {
        // 可选观测。
    }

    /** 记录未命中；已缓存空值不计为 miss。 */
    default void miss(CacheGaugeSource source) {
        // 可选观测。
    }

    /** @param result 固定结果桶，如 success/null/sentinel */
    default void load(CacheGaugeSource source, String result) {
        // 可选观测。
    }

    /** 记录加入已有 single-flight 的等待者。 */
    default void coalescedWait(CacheGaugeSource source) {
        // 可选观测。
    }

    /** @param result 固定 success/failure 结果桶 */
    default void write(CacheGaugeSource source, String result) {
        // 可选观测。
    }

    /** @param result 固定 success/miss/failure 结果桶 */
    default void eviction(CacheGaugeSource source, String result) {
        // 可选观测。
    }

    /** @param source gauge 数据源 */
    default void registerCache(CacheGaugeSource source) {
        // 未接入 gauge 时无操作。
    }
}
