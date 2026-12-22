package com.snail.platform.framework.core.util;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.error.ErrorCode;

/**
 * 参数与状态断言工具。
 *
 * <p>断言失败统一抛出带错误码与参数的 {@link BizException}，替代散落的 if + IllegalArgumentException。</p>
 */
public final class Asserts {

    private Asserts() {
    }

    /**
     * 断言对象非空。
     *
     * @param value 待校验对象
     * @param errorCode 失败时使用的错误码
     * @param args 消息占位参数
     */
    public static void notNull(Object value, ErrorCode errorCode, Object... args) {
        if (value == null) {
            throw new BizException(errorCode, args);
        }
    }

    /**
     * 断言字符串非空白。
     *
     * @param value 待校验字符串
     * @param errorCode 失败时使用的错误码
     * @param args 消息占位参数
     */
    public static void notBlank(String value, ErrorCode errorCode, Object... args) {
        if (value == null || value.isBlank()) {
            throw new BizException(errorCode, args);
        }
    }

    /**
     * 断言条件为真。
     *
     * @param condition 条件表达式
     * @param errorCode 失败时使用的错误码
     * @param args 消息占位参数
     */
    public static void isTrue(boolean condition, ErrorCode errorCode, Object... args) {
        if (!condition) {
            throw new BizException(errorCode, args);
        }
    }

    /**
     * 断言业务状态成立，语义上区别于普通参数校验。
     *
     * @param condition 状态条件
     * @param errorCode 失败时使用的错误码
     * @param args 消息占位参数
     */
    public static void state(boolean condition, ErrorCode errorCode, Object... args) {
        if (!condition) {
            throw new BizException(errorCode, args);
        }
    }

    /**
     * 断言对象非空并返回该对象，便于链式使用。
     *
     * @param value 待校验对象
     * @param errorCode 失败时使用的错误码
     * @param args 消息占位参数
     * @param <T> 对象类型
     * @return 非空对象
     */
    public static <T> T requireNotNull(T value, ErrorCode errorCode, Object... args) {
        // 校验失败时抛出业务异常
        if (value == null) {
            throw new BizException(errorCode, args);
        }
        // 校验通过返回原对象
        return value;
    }
}
