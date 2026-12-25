package com.snail.platform.framework.excel;

/**
 * 导入转换器看到的单元格原始种类，屏蔽底层引擎的数据类型枚举。
 */
public enum ExcelCellKind {
    /** 文本单元格（含读取引擎映射为文本的错误单元格字面量）。 */
    STRING,
    /** 数值单元格，原始十进制值由 {@link ReadCellContext} 提供。 */
    NUMBER,
    /** 布尔单元格。 */
    BOOLEAN,
    /** 空白单元格。 */
    BLANK
}
