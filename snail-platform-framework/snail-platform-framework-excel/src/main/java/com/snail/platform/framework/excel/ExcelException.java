package com.snail.platform.framework.excel;

import com.snail.platform.framework.core.error.ErrorCode;
import com.snail.platform.framework.core.error.SnailException;

/**
 * Excel 模块的统一异常基类，公共异常只携带框架错误码与安全消息参数。
 *
 * <p>底层引擎异常仅作为诊断 cause 保留，不把引擎类型暴露到公共签名。</p>
 */
public class ExcelException extends SnailException {

    /**
     * 使用错误码与安全消息参数构造异常。
     *
     * @param errorCode 框架错误码
     * @param args 安全消息参数，不包含整格原文或本机路径
     */
    public ExcelException(ErrorCode errorCode, Object... args) {
        super(errorCode, args);
    }

    /**
     * 使用错误码、诊断 cause 与安全消息参数构造异常。
     *
     * @param errorCode 框架错误码
     * @param cause 底层诊断原因，仅作为 cause 保留而不拼接其消息到对外消息
     * @param args 安全消息参数
     */
    public ExcelException(ErrorCode errorCode, Throwable cause, Object... args) {
        super(errorCode, args);
        if (cause != null) {
            // SnailException 未提供 cause 构造器，这里补充诊断链且保持对外消息仍为错误码
            initCause(cause);
        }
    }
}
