package com.snail.platform.framework.cache;

import java.util.Objects;
import java.util.Optional;

/**
 * 读取结果三态：真实命中、未命中以及“已缓存的空值”。
 *
 * <p>把空值命中与未命中分开，才能阻止空结果反复回源，也避免把空值误当业务值。</p>
 *
 * @param <T> 非空业务值类型
 */
public final class CacheLookup<T> {

    /** 读取状态。 */
    public enum State {
        /** 找到非空值。 */
        HIT,
        /** 没有可用值，需要回源。 */
        MISS,
        /** 找到了有效空值哨兵，无需回源。 */
        NULL
    }

    /** 本次状态。 */
    private final State state;
    /** 仅 HIT 持有的非空值。 */
    private final T value;

    /** 使用已确认与状态匹配的值构造。 */
    private CacheLookup(State state, T value) {
        this.state = state;
        this.value = value;
    }

    /** @param value 非空业务值 @param <T> 值类型 @return HIT 结果 */
    public static <T> CacheLookup<T> hit(T value) {
        return new CacheLookup<>(State.HIT, Objects.requireNonNull(value, "hit value"));
    }

    /** @param <T> 值类型 @return 未命中单例 */
    @SuppressWarnings("unchecked")
    public static <T> CacheLookup<T> miss() {
        return (CacheLookup<T>) MISS;
    }

    /** @param <T> 值类型 @return 空值哨兵命中单例 */
    @SuppressWarnings("unchecked")
    public static <T> CacheLookup<T> nullValue() {
        return (CacheLookup<T>) NULL_VALUE;
    }

    /** 不可变、无状态 MISS 实例。 */
    private static final CacheLookup<Object> MISS = new CacheLookup<>(State.MISS, null);
    /** 不可变、无状态 NULL 实例。 */
    private static final CacheLookup<Object> NULL_VALUE = new CacheLookup<>(State.NULL, null);

    /** @return 三态结果 */
    public State state() { return state; }
    /** @return 是否找到非空值 */
    public boolean isHit() { return state == State.HIT; }
    /** @return 是否缓存了空值 */
    public boolean isNullValue() { return state == State.NULL; }
    /** @return 是否必须回源 */
    public boolean isMiss() { return state == State.MISS; }

    /** @return HIT 的非空值；其它状态为空 */
    public Optional<T> value() {
        return Optional.ofNullable(value);
    }
}
