package com.snail.platform.framework.core.error;

import java.util.Arrays;
import java.util.Objects;

/**
 * 统一异常基类。
 *
 * <p>异常只携带错误码与消息参数，不拼接中文/英文文案；由 framework-web 统一解析本地化消息。</p>
 */
public class SnailException extends RuntimeException {

    /** 错误码定义。 */
    private final ErrorCode errorCode;

    /** 消息占位参数，构造时做防御性拷贝。 */
    private final Object[] args;

    /** 本次异常对应的 HTTP 状态码。 */
    private final int httpStatus;

    /**
     * 使用错误码默认 HTTP 状态构造异常。
     *
     * @param errorCode 错误码
     * @param args 消息占位参数
     */
    public SnailException(ErrorCode errorCode, Object... args) {
        this(errorCode, requireErrorCode(errorCode).defaultHttpStatus(), args);
    }

    /**
     * 使用错误码并覆盖 HTTP 状态构造异常。
     *
     * @param errorCode 错误码
     * @param httpStatus 覆盖的 HTTP 状态码
     * @param args 消息占位参数
     */
    public SnailException(ErrorCode errorCode, int httpStatus, Object... args) {
        // 使用错误码作为异常原始 message，避免在 core 中硬编码提示文案
        super(requireErrorCode(errorCode).code());
        this.errorCode = errorCode;
        // 参数数组复制为不可外部修改的副本
        this.args = args == null ? new Object[0] : args.clone();
        this.httpStatus = httpStatus;
    }

    /**
     * 校验错误码非空。
     *
     * @param errorCode 错误码
     * @return 非空错误码
     */
    private static ErrorCode requireErrorCode(ErrorCode errorCode) {
        return Objects.requireNonNull(errorCode, "errorCode must not be null");
    }

    /**
     * 获取错误码。
     *
     * @return 错误码定义
     */
    public ErrorCode getErrorCode() {
        return errorCode;
    }

    /**
     * 获取消息占位参数副本。
     *
     * @return 参数副本
     */
    public Object[] getArgs() {
        return Arrays.copyOf(args, args.length);
    }

    /**
     * 获取异常对应的 HTTP 状态码。
     *
     * @return HTTP 状态码
     */
    public int getHttpStatus() {
        return httpStatus;
    }
}
