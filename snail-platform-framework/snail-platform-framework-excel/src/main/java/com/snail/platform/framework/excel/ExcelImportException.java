package com.snail.platform.framework.excel;

import com.snail.platform.framework.core.error.ErrorCode;

/**
 * 导入过程中不可继续的结构性、安全性或资源类错误。
 *
 * <p>抛出该异常时任务立即终止；若异常发生在表头校验通过之后，业务回调可能已经收到部分成功行，调用方需自行处理部分成功语义。</p>
 */
public class ExcelImportException extends ExcelException {

    /**
     * 使用错误码与安全消息参数构造异常。
     *
     * @param errorCode 框架错误码
     * @param args 安全消息参数
     */
    public ExcelImportException(ErrorCode errorCode, Object... args) {
        super(errorCode, args);
    }

    /**
     * 使用错误码、诊断 cause 与安全消息参数构造异常。
     *
     * @param errorCode 框架错误码
     * @param cause 底层诊断原因
     * @param args 安全消息参数
     */
    public ExcelImportException(ErrorCode errorCode, Throwable cause, Object... args) {
        super(errorCode, cause, args);
    }
}
