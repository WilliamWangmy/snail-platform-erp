package com.snail.platform.framework.excel.convert;

import com.snail.platform.framework.excel.ExcelRowErrorCode;
import java.util.Arrays;

/**
 * 单元格值转换失败时由内置或自定义转换器抛出的受控异常。
 *
 * <p>导入器会捕获它并转换为带稳定行、列位置的 {@link com.snail.platform.framework.excel.RowError}；
 * 参数只应放入类型名、长度、单元格种类等安全值，不得放整格原文。</p>
 */
public class CellConversionException extends RuntimeException {

    /** 稳定错误码文本。 */
    private final String errorCode;
    /** 消息资源 key。 */
    private final String messageKey;
    /** 安全消息参数，构造时防御性拷贝。 */
    private final Object[] args;

    /**
     * 使用行级错误码与安全参数构造异常。
     *
     * @param errorCode 行级错误码
     * @param args 安全消息参数
     */
    public CellConversionException(ExcelRowErrorCode errorCode, Object... args) {
        this(errorCode.code(), errorCode.messageKey(), args);
    }

    /**
     * 使用行级错误码、诊断 cause 与安全参数构造异常。
     *
     * @param errorCode 行级错误码
     * @param cause 底层诊断原因，不拼接其消息到错误码
     * @param args 安全消息参数
     */
    public CellConversionException(ExcelRowErrorCode errorCode, Throwable cause, Object... args) {
        this(errorCode.code(), errorCode.messageKey(), args);
        if (cause != null) {
            initCause(cause);
        }
    }

    /**
     * 使用自定义错误码、消息 key 与安全参数构造异常。
     *
     * @param errorCode 稳定错误码文本
     * @param messageKey 消息资源 key
     * @param args 安全消息参数
     */
    public CellConversionException(String errorCode, String messageKey, Object... args) {
        // 异常 message 只放错误码，避免把用户单元格内容带进日志或上层消息模板
        super(errorCode);
        this.errorCode = errorCode;
        this.messageKey = messageKey;
        this.args = args == null ? new Object[0] : args.clone();
    }

    /**
     * 稳定错误码文本。
     *
     * @return 错误码
     */
    public String errorCode() {
        return errorCode;
    }

    /**
     * 消息资源 key。
     *
     * @return 消息 key
     */
    public String messageKey() {
        return messageKey;
    }

    /**
     * 安全消息参数副本。
     *
     * @return 参数数组副本
     */
    public Object[] args() {
        return Arrays.copyOf(args, args.length);
    }
}
