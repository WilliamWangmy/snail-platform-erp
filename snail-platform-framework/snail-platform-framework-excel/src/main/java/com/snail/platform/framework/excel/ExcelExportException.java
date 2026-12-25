package com.snail.platform.framework.excel;

import com.snail.platform.framework.core.error.ErrorCode;

/**
 * 导出过程中列定义、数据转换、数据源、IO 或资源限制失败时抛出的异常。
 *
 * <p>导出采用临时文件隔离：失败时调用方 OutputStream 不会被写入半成品；若失败发生在最终复制阶段，调用方必须丢弃已收到的字节。</p>
 */
public class ExcelExportException extends ExcelException {

    /**
     * 使用错误码与安全消息参数构造异常。
     *
     * @param errorCode 框架错误码
     * @param args 安全消息参数
     */
    public ExcelExportException(ErrorCode errorCode, Object... args) {
        super(errorCode, args);
    }

    /**
     * 使用错误码、诊断 cause 与安全消息参数构造异常。
     *
     * @param errorCode 框架错误码
     * @param cause 底层诊断原因
     * @param args 安全消息参数
     */
    public ExcelExportException(ErrorCode errorCode, Throwable cause, Object... args) {
        super(errorCode, cause, args);
    }
}
