package com.snail.platform.framework.excel;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * 一个导出 Sheet 的声明：名称、列定义、分页数据源以及行到列值的映射。
 *
 * <p>一个导出任务可以声明多个 Sheet，每个 Sheet 独立使用自己的分页数据源与列顺序。表头单元格使用字面值，
 * 表格不绑定 i18n；需要本地化时由调用方传入已解析的表头文本。</p>
 *
 * @param <T> 行数据类型
 */
public final class ExportSheet<T> {

    /** Sheet 名称（Excel 限制 31 字符且不含 []:*?/\）。 */
    private final String sheetName;
    /** 声明列，顺序即写入顺序。 */
    private final List<ExcelColumn<?>> columns;
    /** 分页数据源，逐页拉取。 */
    private final PagedDataSource<T> dataSource;
    /** 行到值的映射函数，返回数组长度须等于列数。 */
    private final Function<? super T, Object[]> valuesMapper;
    /** 数据页大小提示，传给数据源同时作为单页上限提示。 */
    private final int pageSize;

    /**
     * 私有构造，仅由静态工厂创建。
     *
     * @param builder 构造器
     */
    private ExportSheet(Builder<T> builder) {
        this.sheetName = builder.sheetName;
        this.columns = List.copyOf(builder.columns);
        this.dataSource = builder.dataSource;
        this.valuesMapper = builder.valuesMapper;
        this.pageSize = builder.pageSize;
    }

    /**
     * 创建一个导出 Sheet 构造器。
     *
     * @param sheetName Sheet 名称
     * @param columns 声明列，至少一列
     * @param dataSource 分页数据源
     * @param valuesMapper 行到列值数组的映射函数，可与列级 valueExtractor 二选一
     * @param <T> 行数据类型
     * @return 新的构造器
     */
    public static <T> Builder<T> builder(String sheetName, List<ExcelColumn<?>> columns,
                                         PagedDataSource<T> dataSource, Function<? super T, Object[]> valuesMapper) {
        return new Builder<>(sheetName, columns, dataSource, valuesMapper);
    }

    /**
     * 创建不提供整体映射函数的导出 Sheet 构造器，改为逐列使用 {@link ExcelColumn#valueExtractor()} 提取值。
     *
     * @param sheetName Sheet 名称
     * @param columns 声明列，每列都必须提供值提取函数
     * @param dataSource 分页数据源
     * @param <T> 行数据类型
     * @return 新的构造器
     */
    public static <T> Builder<T> builder(String sheetName, List<ExcelColumn<?>> columns,
                                         PagedDataSource<T> dataSource) {
        return new Builder<>(sheetName, columns, dataSource, null);
    }

    /**
     * @return Sheet 名称
     */
    public String sheetName() {
        return sheetName;
    }

    /**
     * @return 不可变的声明列列表
     */
    public List<ExcelColumn<?>> columns() {
        return columns;
    }

    /**
     * @return 分页数据源
     */
    public PagedDataSource<T> dataSource() {
        return dataSource;
    }

    /**
     * @return 行到列值数组的映射函数
     */
    public Function<? super T, Object[]> valuesMapper() {
        return valuesMapper;
    }

    /**
     * @return 页大小提示
     */
    public int pageSize() {
        return pageSize;
    }

    /**
     * 导出 Sheet 构造器，校验名称、列与必要回调。
     *
     * @param <T> 行数据类型
     */
    public static final class Builder<T> {

        /** Sheet 名称。 */
        private final String sheetName;
        /** 声明列。 */
        private final List<ExcelColumn<?>> columns;
        /** 分页数据源。 */
        private final PagedDataSource<T> dataSource;
        /** 值映射函数。 */
        private final Function<? super T, Object[]> valuesMapper;
        /** 页大小提示，默认 1000。 */
        private int pageSize = 1000;

        /**
         * 构造器仅由 {@link ExportSheet#builder} 创建。
         *
         * @param sheetName Sheet 名称
         * @param columns 声明列
         * @param dataSource 分页数据源
         * @param valuesMapper 值映射函数
         */
        private Builder(String sheetName, List<ExcelColumn<?>> columns, PagedDataSource<T> dataSource,
                        Function<? super T, Object[]> valuesMapper) {
            this.sheetName = sheetName;
            this.columns = columns == null ? List.of() : List.copyOf(columns);
            this.dataSource = Objects.requireNonNull(dataSource, "dataSource must not be null");
            // 映射函数可为空，此时由导出器逐列调用 valueExtractor；非空性在构建时按列校验
            this.valuesMapper = valuesMapper;
        }

        /**
         * 设置页大小提示（1..100000）。
         *
         * @param value 页大小
         * @return 当前构造器
         */
        public Builder<T> pageSize(int value) {
            this.pageSize = value;
            return this;
        }

        /**
         * 校验并生成导出 Sheet。
         *
         * @return 导出 Sheet
         * @throws IllegalArgumentException 名称为空/超长/含非法字符、列为空或页大小越界时抛出
         */
        public ExportSheet<T> build() {
            if (sheetName == null || sheetName.isBlank()) {
                throw new IllegalArgumentException("sheetName must not be blank");
            }
            if (sheetName.length() > 31) {
                throw new IllegalArgumentException("sheetName must not exceed 31 characters");
            }
            if (sheetName.chars().anyMatch(c -> "[]:*?/\\".indexOf(c) >= 0)) {
                throw new IllegalArgumentException("sheetName contains illegal characters");
            }
            if (columns.isEmpty()) {
                throw new IllegalArgumentException("columns must not be empty");
            }
            if (pageSize < 1 || pageSize > 100_000) {
                throw new IllegalArgumentException("pageSize out of range: " + pageSize);
            }
            // 整行映射与逐列提取至少有一种取值方式，缺失时在构建期报错而非导出中途才失败
            if (valuesMapper == null && columns.stream().anyMatch(column -> column.valueExtractor() == null)) {
                throw new IllegalArgumentException("each column requires valueExtractor when valuesMapper is absent");
            }
            return new ExportSheet<>(this);
        }
    }
}
