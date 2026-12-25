package com.snail.platform.framework.cache;

/**
 * 声明缓存提供者不可用时的降级策略。
 *
 * <p>策略只决定缓存基础设施故障如何处理，不吞掉业务回源异常。</p>
 */
public enum CacheFailurePolicy {

    /** 普通性能缓存可把读故障当未命中，并忽略写/失效故障，但必须留下失败观测。 */
    BEST_EFFORT,

    /** 不可降级的缓存遇到故障、超时或编解码失败时立即抛出框架异常。 */
    STRICT
}
