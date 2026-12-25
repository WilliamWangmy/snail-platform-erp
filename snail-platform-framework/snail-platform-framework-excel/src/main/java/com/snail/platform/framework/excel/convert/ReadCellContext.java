package com.snail.platform.framework.excel.convert;

import com.snail.platform.framework.excel.ExcelCellKind;
import com.snail.platform.framework.excel.ExcelColumn;
import com.snail.platform.framework.excel.ExcelTextResolver;
import java.math.BigDecimal;
import java.time.ZoneId;

/**
 * 导入解码器看到的单元格只读上下文，屏蔽底层引擎的单元格类型。
 *
 * <p>只暴露值语义与显式时区/1904 标志；不暴露引擎对象、工作簿对象或公式文本。</p>
 */
public final class ReadCellContext {

    /** 当前单元格所属列定义。 */
    private final ExcelColumn<?> column;
    /** Excel 行号（1 开始，包含表头计数）。 */
    private final int rowNumber;
    /** Excel 列索引（0 开始，A 列为 0）。 */
    private final int columnIndex;
    /** 单元格原始种类。 */
    private final ExcelCellKind cellKind;
    /** 文本原始值（仅 STRING 非空）。 */
    private final String textValue;
    /** 数值原始十进制值，保留 XML 中的完整精度（仅 NUMBER 非空）。 */
    private final BigDecimal numberValue;
    /** 布尔原始值（仅 BOOLEAN 非空）。 */
    private final Boolean booleanValue;
    /** 导入选项声明的显式时区，用于需要时区的业务转换器，不依赖 JVM 默认时区。 */
    private final ZoneId zoneId;
    /** 工作簿是否使用 1904 日期系统。 */
    private final boolean date1904;
    /** 单元格是否带公式；为 true 时值来自策略允许的缓存结果。 */
    private final boolean formula;
    /** 可选的文本解析器，用于枚举映射显示名等。 */
    private final ExcelTextResolver textResolver;

    /**
     * 构造只读单元格上下文，由导入器在解析每行时创建。
     *
     * @param column 列定义
     * @param rowNumber Excel 行号（1 开始）
     * @param columnIndex Excel 列索引（0 开始）
     * @param cellKind 原始种类
     * @param textValue 文本原始值
     * @param numberValue 精确数值
     * @param booleanValue 布尔值
     * @param zoneId 显式时区
     * @param date1904 是否 1904 日期系统
     * @param formula 是否来自公式缓存值
     * @param textResolver 可选文本解析器
     */
    public ReadCellContext(ExcelColumn<?> column, int rowNumber, int columnIndex, ExcelCellKind cellKind,
                           String textValue, BigDecimal numberValue, Boolean booleanValue, ZoneId zoneId,
                           boolean date1904, boolean formula, ExcelTextResolver textResolver) {
        this.column = column;
        this.rowNumber = rowNumber;
        this.columnIndex = columnIndex;
        this.cellKind = cellKind;
        this.textValue = textValue;
        this.numberValue = numberValue;
        this.booleanValue = booleanValue;
        this.zoneId = zoneId;
        this.date1904 = date1904;
        this.formula = formula;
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
     * @return Excel 列索引（0 开始）
     */
    public int columnIndex() {
        return columnIndex;
    }

    /**
     * @return 单元格原始种类
     */
    public ExcelCellKind cellKind() {
        return cellKind;
    }

    /**
     * @return 文本原始值；非字符串单元格返回 null
     */
    public String textValue() {
        return textValue;
    }

    /**
     * @return 精确保留的十进制数值；非数值单元格返回 null
     */
    public BigDecimal numberValue() {
        return numberValue;
    }

    /**
     * @return 布尔值；非布尔单元格返回 null
     */
    public Boolean booleanValue() {
        return booleanValue;
    }

    /**
     * @return 导入选项声明的显式时区
     */
    public ZoneId zoneId() {
        return zoneId;
    }

    /**
     * @return 工作簿是否使用 1904 日期系统
     */
    public boolean date1904() {
        return date1904;
    }

    /**
     * @return 是否来自公式缓存结果
     */
    public boolean formula() {
        return formula;
    }

    /**
     * @return 可选文本解析器，可能为 null
     */
    public ExcelTextResolver textResolver() {
        return textResolver;
    }
}
