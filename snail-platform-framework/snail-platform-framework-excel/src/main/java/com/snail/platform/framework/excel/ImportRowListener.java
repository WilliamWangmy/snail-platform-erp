package com.snail.platform.framework.excel;

import cn.idev.excel.context.AnalysisContext;
import cn.idev.excel.enums.CellDataTypeEnum;
import cn.idev.excel.metadata.data.ReadCellData;
import cn.idev.excel.read.listener.ReadListener;
import com.snail.platform.framework.excel.convert.CellConversionException;
import com.snail.platform.framework.excel.convert.ReadCellContext;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;

/**
 * 单 Sheet 流式导入监听器：逐行做表头结构校验与值转换，只保留有限的错误列表，不缓存数据行。
 *
 * <p>由 {@link ExcelImporter} 在每次任务中新建使用一次；引擎类型只在包内出现。</p>
 */
final class ImportRowListener implements ReadListener<Map<Integer, ReadCellData<?>>> {

    /** 导入配置（列声明、表头、策略、错误上限等）。 */
    private final ImportOptions options;
    /** 资源上限。 */
    private final ExcelLimits limits;
    /** 工作簿日期系统是否为 1904，由预检阶段解析得到。 */
    private final boolean date1904;
    /** 超时/取消检查器。 */
    private final TaskGuard guard;
    /** 成功行回调，由调用方负责业务消费。 */
    private final Consumer<ImportedRow> consumer;
    /** 按声明顺序排列的列定义。 */
    private final List<ExcelColumn<?>> columns;
    /** 列 id 列表，行对象共享同一不可变引用。 */
    private final List<String> columnIds;
    /** 列 id 到声明下标。 */
    private final Map<String, Integer> indexById;
    /** 每列可匹配的表头文本集合（含 i18n 解析后的字面量与别名）。 */
    private final List<Set<String>> labelsByColumn;
    /** 每列的枚举查表结果；未配置枚举映射的列为 null。 */
    private final List<Map<String, Object>> enumLookups;
    /** 文件表头列下标到声明列下标的映射。 */
    private final Map<Integer, Integer> headerToDeclared = new HashMap<>();
    /** 声明列下标到文件表头列下标；-1 表示尚未匹配。 */
    private final int[] declaredToHeader;
    /** 目标 Sheet 名称。 */
    private String sheetName = "";
    /** 目标 Sheet 下标。 */
    private int sheetIndex;
    /** 是否已经成功解析表头行。 */
    private boolean headerSeen;
    /** 表头占据的最大列下标 + 1，用于识别表头之外的数据单元格。 */
    private int headerWidth;
    /** 已统计的数据行数（不含跳过的空行）。 */
    private long totalRows;
    /** 成功回调的数据行数。 */
    private long successRows;
    /** 存在至少一个字段错误的数据行数。 */
    private long failedRows;
    /** 已收集的行错误（不超过 maxErrors）。 */
    private final List<RowError> errors = new ArrayList<>();
    /** 是否因达到错误上限而丢弃了后续错误。 */
    private boolean truncated;

    /**
     * @param options 导入配置
     * @param limits 资源上限
     * @param date1904 是否 1904 日期系统
     * @param guard 任务检查器
     * @param consumer 成功行消费者
     */
    ImportRowListener(ImportOptions options, ExcelLimits limits, boolean date1904,
                      TaskGuard guard, Consumer<ImportedRow> consumer) {
        this.options = options;
        this.limits = limits;
        this.date1904 = date1904;
        this.guard = guard;
        this.consumer = consumer;
        this.columns = options.columns();
        this.columnIds = columns.stream().map(ExcelColumn::id).toList();
        Map<String, Integer> index = new LinkedHashMap<>();
        for (int i = 0; i < columns.size(); i++) {
            index.put(columns.get(i).id(), i);
        }
        this.indexById = Map.copyOf(index);
        ExcelTextResolver resolver = options.textResolver();
        List<Set<String>> labels = new ArrayList<>(columns.size());
        List<Map<String, Object>> lookups = new ArrayList<>(columns.size());
        for (ExcelColumn<?> column : columns) {
            labels.add(column.matchingLabels(resolver));
            if (column.enumMapping() != null) {
                Map<String, Object> lookup = new LinkedHashMap<>();
                lookup.putAll(column.enumMapping().lookup(resolver));
                lookups.add(lookup);
            } else {
                lookups.add(null);
            }
        }
        this.labelsByColumn = List.copyOf(labels);
        this.enumLookups = lookups;
        this.declaredToHeader = new int[columns.size()];
        java.util.Arrays.fill(this.declaredToHeader, -1);
    }

    /**
     * 绑定已校验的目标 Sheet 标识。
     *
     * @param index 实际 Sheet 下标
     * @param name 实际 Sheet 名称
     */
    void prepare(int index, String name) {
        this.sheetIndex = index;
        this.sheetName = name;
    }

    /**
     * 逐行接收引擎回调：先定位/校验表头，再按声明列转换并回调业务消费者。
     *
     * @param data 当前行“列下标 → 单元格”稀疏视图
     * @param context 引擎解析上下文
     */
    @Override
    public void invoke(Map<Integer, ReadCellData<?>> data, AnalysisContext context) {
        guard.checkpoint();
        Map<Integer, ReadCellData<?>> row = data == null ? Map.of() : data;
        int rowNumber = context.readRowHolder().getRowIndex() + 1;
        if (!headerSeen) {
            // 表头行之前的标题/说明行直接跳过；越过表头行仍未见表头则说明目标行缺失
            if (rowNumber < options.headerRowNumber()) {
                return;
            }
            if (rowNumber > options.headerRowNumber()) {
                throw new ExcelImportException(ExcelErrorCode.HEADER_ROW_MISSING, options.headerRowNumber());
            }
            processHeader(row);
            headerSeen = true;
            return;
        }
        if (rowNumber <= options.headerRowNumber()) {
            return;
        }
        processDataRow(row, rowNumber);
    }

    /**
     * 解析并严格校验表头：显式列索引优先绑定、文本匹配只处理未绑定列，再校验列上限、
     * 未知列策略、重复列、缺失列与声明顺序。
     *
     * @param row 表头行单元格
     */
    private void processHeader(Map<Integer, ReadCellData<?>> row) {
        TreeMap<Integer, ReadCellData<?>> cells = new TreeMap<>(row);
        if (cells.isEmpty()) {
            throw new ExcelImportException(ExcelErrorCode.HEADER_ROW_MISSING, options.headerRowNumber());
        }
        int maxHeaderColumn = cells.lastKey();
        // 显式索引列先占用物理列位置：之后按文本匹配时跳过这些列与位置，避免同一物理列被重复绑定
        boolean[] fixed = new boolean[columns.size()];
        for (int ci = 0; ci < columns.size(); ci++) {
            Integer explicitIndex = columns.get(ci).columnIndex();
            if (explicitIndex == null) {
                continue;
            }
            fixed[ci] = true;
            declaredToHeader[ci] = explicitIndex;
            headerToDeclared.put(explicitIndex, ci);
            maxHeaderColumn = Math.max(maxHeaderColumn, explicitIndex);
        }
        if (maxHeaderColumn + 1 > limits.maxColumns()) {
            throw new ExcelImportException(ExcelErrorCode.COLUMN_LIMIT_EXCEEDED, limits.maxColumns());
        }
        headerWidth = maxHeaderColumn + 1;
        boolean anyLabel = false;
        // 显式索引位置允许空表头；若非空则必须属于该列声明的表头/别名，防止模板错位被静默接受
        for (int ci = 0; ci < columns.size(); ci++) {
            if (!fixed[ci]) {
                continue;
            }
            String text = headerText(cells.get(declaredToHeader[ci]));
            if (text == null) {
                continue;
            }
            anyLabel = true;
            if (!labelsByColumn.get(ci).contains(text)) {
                throw new ExcelImportException(ExcelErrorCode.COLUMN_HEADER_MISMATCH, columns.get(ci).id());
            }
        }
        for (Map.Entry<Integer, ReadCellData<?>> entry : cells.entrySet()) {
            if (headerToDeclared.containsKey(entry.getKey())) {
                // 已由显式索引占用的物理列不再参与文本匹配
                continue;
            }
            String text = headerText(entry.getValue());
            if (text == null) {
                continue;
            }
            anyLabel = true;
            List<Integer> matches = new ArrayList<>();
            for (int ci = 0; ci < columns.size(); ci++) {
                if (!fixed[ci] && labelsByColumn.get(ci).contains(text)) {
                    matches.add(ci);
                }
            }
            if (matches.isEmpty()) {
                if (options.unknownColumnPolicy() == UnknownColumnPolicy.FAIL) {
                    throw new ExcelImportException(ExcelErrorCode.UNKNOWN_COLUMN, text);
                }
                continue;
            }
            if (matches.size() > 1) {
                // 多个声明列接受同一表头文本时无法确定归属，按重名列结构错误处理
                throw new ExcelImportException(ExcelErrorCode.DUPLICATE_COLUMN, text);
            }
            int declared = matches.get(0);
            if (declaredToHeader[declared] >= 0) {
                // 同一未显式绑定列被第二个表头文本命中，说明文件出现重复列
                throw new ExcelImportException(ExcelErrorCode.DUPLICATE_COLUMN, columns.get(declared).id());
            }
            declaredToHeader[declared] = entry.getKey();
            headerToDeclared.put(entry.getKey(), declared);
        }
        if (!anyLabel) {
            throw new ExcelImportException(ExcelErrorCode.HEADER_ROW_MISSING, options.headerRowNumber());
        }
        for (int ci = 0; ci < columns.size(); ci++) {
            if (declaredToHeader[ci] < 0) {
                throw new ExcelImportException(ExcelErrorCode.COLUMN_MISSING, columns.get(ci).id());
            }
        }
        if (options.requireDeclarationOrder()) {
            for (int ci = 1; ci < columns.size(); ci++) {
                if (declaredToHeader[ci] <= declaredToHeader[ci - 1]) {
                    throw new ExcelImportException(ExcelErrorCode.COLUMN_ORDER_MISMATCH, columns.get(ci).id());
                }
            }
        }
    }

    /**
     * 读取表头单元格的展示文本并去除首尾空白；空单元格返回 null。表头只做结构匹配，不执行公式。
     *
     * @param cell 表头单元格
     * @return 去空白后的文本，空白时为 null
     */
    private static String headerText(ReadCellData<?> cell) {
        if (cell == null) {
            return null;
        }
        CellDataTypeEnum type = cell.getType();
        if (type == null || type == CellDataTypeEnum.EMPTY) {
            return null;
        }
        String text;
        if (type == CellDataTypeEnum.NUMBER) {
            BigDecimal number = cell.getOriginalNumberValue();
            if (number == null) {
                number = cell.getNumberValue();
            }
            text = number == null ? null : number.stripTrailingZeros().toPlainString();
        } else if (type == CellDataTypeEnum.BOOLEAN) {
            text = Boolean.toString(Boolean.TRUE.equals(cell.getBooleanValue()));
        } else {
            text = cell.getStringValue();
            if (text == null && cell.getData() != null) {
                text = String.valueOf(cell.getData());
            }
        }
        if (text == null) {
            return null;
        }
        String stripped = text.strip();
        return stripped.isEmpty() ? null : stripped;
    }

    /**
     * 处理一行数据：空行策略、行/列上限、越界列检查、逐列转换、错误收集和成功回调。
     *
     * @param row 数据行
     * @param rowNumber Excel 1-based 行号
     */
    private void processDataRow(Map<Integer, ReadCellData<?>> row, int rowNumber) {
        if (options.ignoreEmptyRows() && isEmptyRow(row)) {
            return;
        }
        if (!row.isEmpty()) {
            int lastColumn = java.util.Collections.max(row.keySet());
            if (lastColumn + 1 > limits.maxColumns()) {
                throw new ExcelImportException(ExcelErrorCode.COLUMN_LIMIT_EXCEEDED, limits.maxColumns());
            }
            rejectCellsBeyondHeader(row);
        }
        if (totalRows + 1 > limits.maxRows()) {
            throw new ExcelImportException(ExcelErrorCode.ROW_LIMIT_EXCEEDED, limits.maxRows());
        }
        Object[] values = new Object[columns.size()];
        boolean rowFailed = false;
        for (int ci = 0; ci < columns.size(); ci++) {
            ExcelColumn<?> column = columns.get(ci);
            int excelColumn = declaredToHeader[ci];
            ReadCellData<?> cell = row.get(excelColumn);
            ColumnResult result = readColumn(column, ci, cell, rowNumber, excelColumn);
            if (result.failure != null) {
                rowFailed = true;
                addError(column, excelColumn, rowNumber, result.failure);
            } else {
                values[ci] = result.value;
            }
        }
        totalRows++;
        if (rowFailed) {
            failedRows++;
            return;
        }
        successRows++;
        consumer.accept(new ImportedRow(sheetName, sheetIndex, rowNumber, columnIds, indexById, values));
    }

    /**
     * 识别整行是否为空：忽略空白文本单元格与空公式数据；带公式的单元格不算空。
     *
     * @param row 数据行
     * @return 整行为空时为 true
     */
    private static boolean isEmptyRow(Map<Integer, ReadCellData<?>> row) {
        for (ReadCellData<?> cell : row.values()) {
            if (cell == null || cell.getFormulaData() != null) {
                if (cell != null) {
                    return false;
                }
                continue;
            }
            CellDataTypeEnum type = cell.getType();
            if (type == null || type == CellDataTypeEnum.EMPTY) {
                continue;
            }
            if (isStringType(type)) {
                String text = cell.getStringValue();
                if (text != null && !text.isEmpty()) {
                    return false;
                }
            } else {
                return false;
            }
        }
        return true;
    }

    /**
     * 表头范围外的数据单元格在 FAIL 策略下立即报未知列结构错误；IGNORE 下直接忽略。
     *
     * @param row 数据行
     */
    private void rejectCellsBeyondHeader(Map<Integer, ReadCellData<?>> row) {
        if (options.unknownColumnPolicy() != UnknownColumnPolicy.FAIL) {
            return;
        }
        for (Map.Entry<Integer, ReadCellData<?>> entry : row.entrySet()) {
            if (entry.getKey() >= headerWidth && !isBlankCell(entry.getValue())) {
                throw new ExcelImportException(ExcelErrorCode.UNKNOWN_COLUMN, entry.getKey());
            }
        }
    }

    /**
     * @param cell 单元格
     * @return 是否为空或空白文本
     */
    private static boolean isBlankCell(ReadCellData<?> cell) {
        if (cell == null) {
            return true;
        }
        CellDataTypeEnum type = cell.getType();
        if (type == null || type == CellDataTypeEnum.EMPTY) {
            return true;
        }
        return isStringType(type) && (cell.getStringValue() == null || cell.getStringValue().isEmpty());
    }

    /**
     * 读取并转换单个声明列。错误不直接抛出，而是通过返回值交给调用方按行收集（结构错误除外）。
     *
     * @param column 列声明
     * @param declaredIndex 声明下标（用于取枚举查表）
     * @param cell 原始单元格
     * @param rowNumber Excel 行号
     * @param excelColumn Excel 列下标（0-based）
     * @return 转换结果或行级失败信息
     */
    private ColumnResult readColumn(ExcelColumn<?> column, int declaredIndex, ReadCellData<?> cell,
                                    int rowNumber, int excelColumn) {
        CellDataTypeEnum type = cell == null ? CellDataTypeEnum.EMPTY : cell.getType();
        String text = null;
        BigDecimal number = null;
        Boolean bool = null;
        ExcelCellKind kind;
        if (cell == null || type == null || type == CellDataTypeEnum.EMPTY) {
            kind = ExcelCellKind.BLANK;
        } else if (type == CellDataTypeEnum.NUMBER) {
            BigDecimal original = cell.getOriginalNumberValue();
            number = original != null ? original : cell.getNumberValue();
            kind = number == null ? ExcelCellKind.BLANK : ExcelCellKind.NUMBER;
        } else if (type == CellDataTypeEnum.BOOLEAN) {
            kind = ExcelCellKind.BOOLEAN;
            bool = cell.getBooleanValue();
        } else {
            text = cell.getStringValue();
            if (text == null && cell.getData() != null) {
                text = String.valueOf(cell.getData());
            }
            kind = text == null ? ExcelCellKind.BLANK : ExcelCellKind.STRING;
        }
        boolean formula = cell != null && cell.getFormulaData() != null;
        if (formula) {
            if (options.formulaCellPolicy() == FormulaCellPolicy.REJECT) {
                return ColumnResult.failure(RowFailure.of(ExcelRowErrorCode.FORMULA_CELL_REJECTED));
            }
            if (kind == ExcelCellKind.BLANK) {
                // 只接受缓存值策略下，无缓存结果的公式单元格视为数据错误，绝不触发公式计算
                return ColumnResult.failure(RowFailure.of(ExcelRowErrorCode.FORMULA_CACHE_MISSING));
            }
        }
        if (kind == ExcelCellKind.STRING && CellCodec.isErrorLiteral(text)) {
            if (options.errorCellPolicy() == ErrorCellPolicy.REJECT) {
                return ColumnResult.failure(new RowFailure(ExcelRowErrorCode.ERROR_CELL_VALUE.code(),
                        ExcelRowErrorCode.ERROR_CELL_VALUE.messageKey(), List.of(text)));
            }
            kind = ExcelCellKind.BLANK;
            text = null;
        }
        String effectiveText = kind == ExcelCellKind.STRING && column.trim() ? text.strip() : text;
        boolean missing = kind == ExcelCellKind.BLANK
                || (kind == ExcelCellKind.STRING && effectiveText.isEmpty());
        if (missing) {
            if (column.required()) {
                return ColumnResult.failure(RowFailure.of(ExcelRowErrorCode.REQUIRED_VALUE_MISSING));
            }
            return ColumnResult.ok(null);
        }
        if (kind == ExcelCellKind.STRING) {
            int limit = column.maxTextLength() == null ? limits.maxTextLength()
                    : Math.min(limits.maxTextLength(), column.maxTextLength());
            if (text.length() > limit) {
                return ColumnResult.failure(new RowFailure(ExcelRowErrorCode.TEXT_TOO_LONG.code(),
                        ExcelRowErrorCode.TEXT_TOO_LONG.messageKey(), List.of(limit, text.length())));
            }
        }
        try {
            ReadCellContext context = new ReadCellContext(column, rowNumber, excelColumn, kind, text, number,
                    bool, options.zoneId(), date1904, formula, options.textResolver());
            Object decoded = CellCodec.decode(column, context, enumLookups.get(declaredIndex));
            if (decoded == null && column.required()) {
                return ColumnResult.failure(RowFailure.of(ExcelRowErrorCode.REQUIRED_VALUE_MISSING));
            }
            return ColumnResult.ok(decoded);
        } catch (CellConversionException e) {
            return ColumnResult.failure(new RowFailure(e.errorCode(), e.messageKey(),
                    java.util.Arrays.asList(e.args())));
        } catch (RuntimeException e) {
            // 转换器不应抛出非受检异常；即便发生也只降级为当前行的转换失败，不中断整批
            return ColumnResult.failure(new RowFailure(ExcelRowErrorCode.CONVERSION_FAILED.code(),
                    ExcelRowErrorCode.CONVERSION_FAILED.messageKey(),
                    List.of(column.valueType().getSimpleName())));
        }
    }

    /**
     * 按上限收集行错误；超限时只置截断标记，保证内存有界。
     *
     * @param column 出错列
     * @param excelColumn Excel 列下标
     * @param rowNumber Excel 行号
     * @param failure 错误码、消息 key 与参数
     */
    private void addError(ExcelColumn<?> column, int excelColumn, int rowNumber, RowFailure failure) {
        if (errors.size() >= options.maxErrors()) {
            truncated = true;
            return;
        }
        List<Object> safeArgs = failure.args == null ? List.of()
                : failure.args.stream().filter(Objects::nonNull).toList();
        errors.add(new RowError(sheetName, sheetIndex, rowNumber, column.id(), excelColumn,
                failure.code, failure.messageKey, safeArgs));
    }

    /**
     * 数据区结束后确认表头确实存在；空 Sheet 或缺表头时抛结构错误。
     *
     * @param context 引擎解析上下文
     */
    @Override
    public void doAfterAllAnalysed(AnalysisContext context) {
        guard.checkpoint();
        if (!headerSeen) {
            throw new ExcelImportException(ExcelErrorCode.HEADER_ROW_MISSING, options.headerRowNumber());
        }
    }

    /**
     * @return 汇总本次导入统计与错误列表
     */
    ImportResult result() {
        if (!headerSeen) {
            throw new ExcelImportException(ExcelErrorCode.HEADER_ROW_MISSING, options.headerRowNumber());
        }
        return new ImportResult(sheetName, sheetIndex, totalRows, successRows, failedRows,
                errors.size(), truncated, errors);
    }

    /**
     * @param type 引擎单元格类型
     * @return 是否为文本类（含富文本、日期 ISO 文本）
     */
    private static boolean isStringType(CellDataTypeEnum type) {
        return type == CellDataTypeEnum.STRING || type == CellDataTypeEnum.DIRECT_STRING
                || type == CellDataTypeEnum.RICH_TEXT_STRING || type == CellDataTypeEnum.DATE;
    }

    /** 行错误内容（尚未绑定位置）。 */
    private record RowFailure(String code, String messageKey, List<Object> args) {

        /**
         * @param errorCode 行错误枚举
         * @return 无参数错误
         */
        private static RowFailure of(ExcelRowErrorCode errorCode) {
            return new RowFailure(errorCode.code(), errorCode.messageKey(), List.of());
        }
    }

    /** 单列读取结果：二者其一为 null。 */
    private record ColumnResult(Object value, RowFailure failure) {

        /**
         * @param value 转换成功值（可能为 null）
         * @return 成功结果
         */
        private static ColumnResult ok(Object value) {
            return new ColumnResult(value, null);
        }

        /**
         * @param failure 行级失败
         * @return 失败结果
         */
        private static ColumnResult failure(RowFailure failure) {
            return new ColumnResult(null, failure);
        }
    }

}
