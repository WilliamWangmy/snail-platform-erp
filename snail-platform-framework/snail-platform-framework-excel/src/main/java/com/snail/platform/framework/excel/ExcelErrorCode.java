package com.snail.platform.framework.excel;

import com.snail.platform.framework.core.error.ErrorCode;

/**
 * Excel 模块的结构性、安全性及框架级错误码。
 *
 * <p>行级数据错误请使用 {@link ExcelRowErrorCode}，本枚举只用于必须立即终止任务且不能继续解析的错误。</p>
 */
public enum ExcelErrorCode implements ErrorCode {

    /** 调用参数或列定义不合法。 */
    INVALID_ARGUMENT(400, "excel.error.invalid_argument"),
    /** 文件不是可解析的 xlsx 工作簿。 */
    INVALID_FILE(400, "excel.error.invalid_file"),
    /** 非 xlsx 格式（例如旧版 xls、加密容器或二进制工作簿）。 */
    UNSUPPORTED_FORMAT(400, "excel.error.unsupported_format"),
    /** 加密工作簿不受支持，避免误把密文当作损坏文件。 */
    ENCRYPTED_FILE(400, "excel.error.encrypted_file"),
    /** 含宏或二进制宏工作簿被拒绝。 */
    MACRO_NOT_ALLOWED(400, "excel.error.macro_not_allowed"),
    /** XML 中出现 DTD 或实体声明，可能导致实体扩展或外部实体访问。 */
    UNSAFE_XML(400, "excel.error.unsafe_xml"),
    /** ZIP 条目名称、重复项或嵌套容器不符合安全约束。 */
    ZIP_UNSAFE_ENTRY(400, "excel.error.zip_unsafe_entry"),
    /** 输入字节数超过限制。 */
    INPUT_TOO_LARGE(413, "excel.error.input_too_large"),
    /** 导出文件字节数超过限制。 */
    OUTPUT_TOO_LARGE(413, "excel.error.output_too_large"),
    /** ZIP 条目数量超过限制。 */
    ZIP_ENTRY_COUNT_EXCEEDED(413, "excel.error.zip_entry_count_exceeded"),
    /** 实际累计解压字节数超过限制。 */
    ZIP_UNCOMPRESSED_SIZE_EXCEEDED(413, "excel.error.zip_uncompressed_size_exceeded"),
    /** 单个 ZIP 条目实际解压字节数超过限制。 */
    ZIP_ENTRY_UNCOMPRESSED_SIZE_EXCEEDED(413, "excel.error.zip_entry_uncompressed_size_exceeded"),
    /** 实际累计压缩比超过限制。 */
    ZIP_COMPRESSION_RATIO_EXCEEDED(413, "excel.error.zip_compression_ratio_exceeded"),
    /** 工作表数量超过限制。 */
    SHEET_LIMIT_EXCEEDED(400, "excel.error.sheet_limit_exceeded"),
    /** 数据行数超过限制。 */
    ROW_LIMIT_EXCEEDED(400, "excel.error.row_limit_exceeded"),
    /** 列数超过限制。 */
    COLUMN_LIMIT_EXCEEDED(400, "excel.error.column_limit_exceeded"),
    /** 单个单元格文本超过限制。 */
    TEXT_TOO_LONG(400, "excel.error.text_too_long"),
    /** 共享字符串条目数超过限制。 */
    SHARED_STRINGS_LIMIT_EXCEEDED(400, "excel.error.shared_strings_limit_exceeded"),
    /** 单元格样式数量超过限制。 */
    STYLES_LIMIT_EXCEEDED(400, "excel.error.styles_limit_exceeded"),
    /** 合并单元格数量超过限制。 */
    MERGED_CELLS_LIMIT_EXCEEDED(400, "excel.error.merged_cells_limit_exceeded"),
    /** 共享字符串与内联字符串累计文本字符数超过限制。 */
    CUMULATIVE_TEXT_LENGTH_EXCEEDED(400, "excel.error.cumulative_text_length_exceeded"),
    /** 指定的 Sheet 不存在。 */
    SHEET_NOT_FOUND(400, "excel.error.sheet_not_found"),
    /** 指定表头行缺失或为空。 */
    HEADER_ROW_MISSING(400, "excel.error.header_row_missing"),
    /** 声明列在表头中找不到。 */
    COLUMN_MISSING(400, "excel.error.column_missing"),
    /** 声明列或表头出现重复列。 */
    DUPLICATE_COLUMN(400, "excel.error.duplicate_column"),
    /** 表头出现未声明的列。 */
    UNKNOWN_COLUMN(400, "excel.error.unknown_column"),
    /** 严格模式下实际列顺序与声明顺序不一致。 */
    COLUMN_ORDER_MISMATCH(400, "excel.error.column_order_mismatch"),
    /** 显式列索引位置的非空表头文本不属于该列声明的表头或别名。 */
    COLUMN_HEADER_MISMATCH(400, "excel.error.column_header_mismatch"),
    /** 任务超过配置的耗时上限。 */
    TIMEOUT(408, "excel.error.timeout"),
    /** 调用方主动取消任务。 */
    CANCELLED(409, "excel.error.cancelled"),
    /** 输入输出流读写失败。 */
    IO_ERROR(500, "excel.error.io_error"),
    /** 导出分页数据源读取失败。 */
    DATA_SOURCE_ERROR(500, "excel.error.data_source_error"),
    /** 导出值无法转换为受支持的单元格值。 */
    CONVERSION_FAILED(500, "excel.error.conversion_failed"),
    /** 策略为拒绝时，不可信字符串以公式危险前缀开头。 */
    FORMULA_INJECTION_REJECTED(400, "excel.error.formula_injection_rejected"),
    /** 字符串包含 XML 1.0 非法字符或未配对代理项。 */
    ILLEGAL_CHARACTER(400, "excel.error.illegal_character"),
    /** 底层流式引擎抛出未归类异常。 */
    ENGINE_ERROR(500, "excel.error.engine_error");

    /** 稳定的错误码文本，供调用方与日志低基数统计使用。 */
    private final String code;
    /** 消息资源 key，不包含拼接后的用户数据。 */
    private final String messageKey;
    /** 默认 HTTP 状态码，由上层 Web 适配决定是否使用。 */
    private final int httpStatus;

    /**
     * 构造错误码定义；稳定错误码由枚举名加 EXCEL_ 前缀派生，避免与消息 key 混用。
     *
     * @param httpStatus 默认 HTTP 状态码
     * @param messageKey 消息资源 key
     */
    ExcelErrorCode(int httpStatus, String messageKey) {
        this.code = "EXCEL_" + name();
        this.messageKey = messageKey;
        this.httpStatus = httpStatus;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String messageKey() {
        return messageKey;
    }

    @Override
    public int defaultHttpStatus() {
        return httpStatus;
    }
}
