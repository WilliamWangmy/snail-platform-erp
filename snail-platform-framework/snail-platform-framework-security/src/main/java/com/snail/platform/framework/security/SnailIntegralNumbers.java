package com.snail.platform.framework.security;

import java.math.BigInteger;

/**
 * 平台声明整数值的严格解析工具。
 *
 * <p>仅接受真实整数类型（{@link Byte}/{@link Short}/{@link Integer}/{@link Long}/{@link BigInteger}）
 * 且落在 {@code long} 范围内的值；{@link Double}/{@link Float} 即使数值恰为整数也拒绝，
 * 避免小数、NaN、Infinity 或超出范围的浮点在 {@code longValue()} 时被静默截断或饱和。</p>
 */
public final class SnailIntegralNumbers {

    private SnailIntegralNumbers() {
    }

    /**
     * 将声明值严格转换为 {@code long}。
     *
     * @param number 声明值，可为 null
     * @return 整数值；非整数类型或超出 {@code long} 范围时返回 null
     */
    public static Long toLong(Object number) {
        if (number instanceof Byte || number instanceof Short || number instanceof Integer
                || number instanceof Long) {
            return ((Number) number).longValue();
        }
        if (number instanceof BigInteger value) {
            // bitLength() < 64 等价于 [-2^63, 2^63-1]
            return value.bitLength() < Long.SIZE ? value.longValue() : null;
        }
        return null;
    }
}
