package com.snail.platform.framework.excel;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 一行转换成功的导入数据，按声明列顺序暴露值并支持按稳定列标识读取。
 *
 * <p>只在业务回调期间有效；框架不把行对象收集进结果。行对象创建后列值数组不再被修改，但数组元素本身
 * 若为可变业务对象由列转换器负责其不可变性。</p>
 */
public final class ImportedRow {

    /** 来源 Sheet 名称。 */
    private final String sheetName;
    /** 来源 Sheet 索引（0 开始）。 */
    private final int sheetIndex;
    /** 来源 Excel 行号（1 开始）。 */
    private final int rowNumber;
    /** 声明列标识顺序列表，与 values 下标一致。 */
    private final List<String> columnIds;
    /** 列标识到声明列下标的共享只读索引，由导入器一次构建多行复用。 */
    private final Map<String, Integer> indexById;
    /** 按声明列顺序存放的转换后值；空单元格为 null。 */
    private final Object[] values;

    /**
     * 由导入器构造一行数据，构造时复制值数组防止外部修改。
     *
     * @param sheetName Sheet 名称
     * @param sheetIndex Sheet 索引
     * @param rowNumber Excel 行号
     * @param columnIds 声明列标识顺序列表
     * @param indexById 列标识到下标索引
     * @param values 按声明列顺序的值数组
     */
    ImportedRow(String sheetName, int sheetIndex, int rowNumber, List<String> columnIds,
                Map<String, Integer> indexById, Object[] values) {
        this.sheetName = sheetName;
        this.sheetIndex = sheetIndex;
        this.rowNumber = rowNumber;
        this.columnIds = columnIds;
        this.indexById = indexById;
        this.values = Arrays.copyOf(values, values.length);
    }

    /**
     * @return 来源 Sheet 名称
     */
    public String sheetName() {
        return sheetName;
    }

    /**
     * @return 来源 Sheet 索引（0 开始）
     */
    public int sheetIndex() {
        return sheetIndex;
    }

    /**
     * @return 来源 Excel 行号（1 开始）
     */
    public int rowNumber() {
        return rowNumber;
    }

    /**
     * @return 声明列数量
     */
    public int columnCount() {
        return values.length;
    }

    /**
     * @return 按声明顺序排列的不可变列标识列表
     */
    public List<String> columnIds() {
        return columnIds;
    }

    /**
     * 按稳定列标识读取值。
     *
     * @param columnId 声明列标识
     * @return 转换后的值，空单元格为 null
     * @throws IllegalArgumentException 列标识未声明时抛出
     */
    public Object get(String columnId) {
        Integer index = indexById.get(columnId);
        if (index == null) {
            throw new IllegalArgumentException("unknown columnId: " + columnId);
        }
        return values[index];
    }

    /**
     * 按稳定列标识读取并做类型转换。
     *
     * @param columnId 声明列标识
     * @param type 期望类型
     * @param <T> 期望类型参数
     * @return 转换后的值，空单元格为 null
     * @throws IllegalArgumentException 列标识未声明时抛出
     * @throws ClassCastException 实际值与期望类型不兼容时抛出
     */
    public <T> T get(String columnId, Class<T> type) {
        Object value = get(columnId);
        return value == null ? null : type.cast(value);
    }

    /**
     * 按声明顺序下标读取值。
     *
     * @param columnIndex 声明列索引（0 开始）
     * @return 转换后的值
     * @throws IndexOutOfBoundsException 下标越界时抛出
     */
    public Object get(int columnIndex) {
        if (columnIndex < 0 || columnIndex >= values.length) {
            throw new IndexOutOfBoundsException("columnIndex out of range: " + columnIndex);
        }
        return values[columnIndex];
    }

    /**
     * 按声明顺序返回值的不可变视图，每次调用返回新的防御性列表。
     *
     * @return 不可变值列表
     */
    public List<Object> values() {
        return Collections.unmodifiableList(Arrays.asList(values.clone()));
    }
}
