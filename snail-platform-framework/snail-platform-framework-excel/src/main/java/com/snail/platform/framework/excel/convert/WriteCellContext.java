package com.snail.platform.framework.excel.convert;

import com.snail.platform.framework.excel.ExcelColumn;
import com.snail.platform.framework.excel.ExcelTextResolver;
import java.time.ZoneId;

/**
 * 导出编码器看到的只读上下文：当前列、Excel 行号、显式时区与可选文本解析器。
 */
public final class WriteCellContext {

    /** 当前列定义。 */
    private final ExcelColumn<?> column;
    /** 即将写入的 Excel 行号（1 开始，表头占第 1 行时首条数据为第 2 行）。 */
    private final int rowNumber;
    /** 列在声明中的索引（0 开始）。 */
    private final int columnIndex;
    /** 导出选项声明的显式时区，用于瞬时值格式化。 */
    private final ZoneId zoneId;
    /** 可选文本解析器，用于枚举显示名。 */
    private final ExcelTextResolver textResolver;

    /**
     * 构造导出只读上下文。
     *
     * @param column 列定义
     * @param rowNumber Excel 行号（1 开始）
     * @param columnIndex 声明列索引（0 开始）
     * @param zoneId 显式时区
     * @param textResolver 可选文本解析器
     */
    public WriteCellContext(ExcelColumn<?> column, int rowNumber, int columnIndex, ZoneId zoneId,
                            ExcelTextResolver textResolver) {
        this.column = column;
        this.rowNumber = rowNumber;
        this.columnIndex = columnIndex;
        this.zoneId = zoneId;
        this.textResolver = textResolver;
    }

    /**
     * @return 当前列定义
     */
    public ExcelColumn<?> column() {
        return column;
    }

    /**
     * @return Excel 行号（1 开始）
     */
    public int rowNumber() {
        return rowNumber;
    }

    /**
     * @return 声明列索引（0 开始）
     */
    public int columnIndex() {
        return columnIndex;
    }

    /**
     * @return 导出选项声明的显式时区
     */
    public ZoneId zoneId() {
        return zoneId;
    }

    /**
     * @return 可选文本解析器，可能为 null
     */
    public ExcelTextResolver textResolver() {
        return textResolver;
    }
}
