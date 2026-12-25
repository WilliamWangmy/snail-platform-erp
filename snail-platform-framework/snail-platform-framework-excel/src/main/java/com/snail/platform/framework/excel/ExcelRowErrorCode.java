package com.snail.platform.framework.excel;

import com.snail.platform.framework.core.error.ErrorCode;

/**
 * 可定位到行与列的导入、导出行级数据错误码。
 *
 * <p>这些错误默认被收集为 {@link RowError}，不会立即终止整个文件；消息参数只放类型名、长度等安全值。</p>
 */
public enum ExcelRowErrorCode implements ErrorCode {

    /** 声明为必填的列值为空。 */
    REQUIRED_VALUE_MISSING("excel.row.required_value_missing"),
    /** 单元格文本超长。参数：上限、实际长度。 */
    TEXT_TOO_LONG("excel.row.text_too_long"),
    /** 自定义转换器抛出失败。参数：目标类型简单名。 */
    CONVERSION_FAILED("excel.row.conversion_failed"),
    /** 数值文本或数值单元格无法按目标类型精确解析。参数：目标类型、单元格种类。 */
    INVALID_NUMBER("excel.row.invalid_number"),
    /** 整数值溢出或含小数。参数：目标类型、单元格种类。 */
    INVALID_INTEGER("excel.row.invalid_integer"),
    /** 布尔文本或单元格值无法解析。参数：单元格种类。 */
    INVALID_BOOLEAN("excel.row.invalid_boolean"),
    /** 日期文本或 Excel 序列日期非法。参数：目标类型、单元格种类或原因码。 */
    INVALID_DATE("excel.row.invalid_date"),
    /** 枚举文本未命中显式映射。参数：枚举类型简单名。 */
    ENUM_NOT_MAPPED("excel.row.enum_not_mapped"),
    /** 枚举类型缺少显式映射。参数：枚举类型简单名。 */
    ENUM_MAPPING_MISSING("excel.row.enum_mapping_missing"),
    /** 声明的目标类型不受默认转换器支持。参数：目标类型简单名。 */
    UNSUPPORTED_TYPE("excel.row.unsupported_type"),
    /** 公式单元格按拒绝策略处理。无用户值参数。 */
    FORMULA_CELL_REJECTED("excel.row.formula_cell_rejected"),
    /** 接受缓存值的策略下，公式单元格没有可用的缓存结果。 */
    FORMULA_CACHE_MISSING("excel.row.formula_cache_missing"),
    /** Excel 错误单元格（如 #DIV/0!）按拒绝策略处理。参数：固定错误字面量。 */
    ERROR_CELL_VALUE("excel.row.error_cell_value");

    /** 稳定错误码文本。 */
    private final String code;
    /** 消息资源 key。 */
    private final String messageKey;

    /**
     * 构造行级错误码。
     *
     * @param messageKey 消息资源 key
     */
    ExcelRowErrorCode(String messageKey) {
        this.code = "EXCEL_ROW_" + name();
        this.messageKey = messageKey;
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
        // 行级错误由导入结果承载，不单独响应 HTTP，固定返回 400 仅为满足统一错误码契约
        return 400;
    }
}
