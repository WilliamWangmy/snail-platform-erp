package com.snail.platform.framework.excel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.assertj.core.api.Assertions.tuple;

import com.snail.platform.framework.excel.XlsxTestSupport.Cell;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.TimeZone;

/**
 * 导入侧自动化测试：使用手写最小 OOXML 工作簿覆盖表头结构校验、行错误收集、公式/错误单元格策略、
 * 日期序列换算与默认时区无关性，不依赖网络、数据库或真实业务场景。
 */
class ExcelImportTest {

    /** 测试使用的显式业务时区。 */
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    /** 另一显式时区，用于验证结果只由显式配置决定。 */
    private static final ZoneId UTC = ZoneId.of("UTC");

    /** 被测导入入口。 */
    private final ExcelImporter importer = new ExcelImporter();

    /** 测试用枚举。 */
    enum Status { ACTIVE, INACTIVE }

    /** 测试用行 DTO。 */
    record Row(Long id, String name) { }

    /**
     * 构造测试用枚举映射。
     *
     * @return ACTIVE/INACTIVE 到中文标签的映射
     */
    private static EnumMapping<Status> statusMapping() {
        return EnumMapping.builder(Status.class)
                .option(Status.ACTIVE, "启用")
                .option(Status.INACTIVE, "停用")
                .build();
    }

    /**
     * 构造一行单元格。
     *
     * @param cells 行内单元格，按列顺序排列
     * @return 可变行列表
     */
    private static List<Cell> row(Cell... cells) {
        return new ArrayList<>(Arrays.asList(cells));
    }

    /**
     * 生成单 Sheet 工作簿。
     *
     * @param sheetName Sheet 名称
     * @param rows 行集合
     * @return xlsx 字节
     * @throws IOException 写出失败
     */
    private static byte[] xlsx(String sheetName, List<List<Cell>> rows) throws IOException {
        return new XlsxTestSupport.Workbook().sheet(sheetName, rows).bytes();
    }

    /**
     * 断言导入抛出指定结构错误且不向业务消费者提交任何行。
     *
     * @param bytes 工作簿字节
     * @param options 导入选项
     * @param expected 期望的框架错误码
     */
    private void assertStructureError(byte[] bytes, ImportOptions options, ExcelErrorCode expected) {
        List<ImportedRow> received = new ArrayList<>();
        ExcelImportException error = catchThrowableOfType(
                () -> importer.importExcel(new ByteArrayInputStream(bytes), options, received::add),
                ExcelImportException.class);
        assertThat(error).as("应抛出 ExcelImportException(%s)", expected.code()).isNotNull();
        assertThat(((ExcelException) error).getErrorCode().code()).isEqualTo(expected.code());
        assertThat(received).isEmpty();
    }

    /**
     * 表头结构错误必须立即失败且不得交付任何数据行；同时验证别名匹配、未知列策略与声明顺序开关。
     *
     * @throws IOException 生成工作簿失败
     */
    @Test
    void rejectsStructuralErrorsImmediatelyAndSupportsAliasesAndIgnorePolicy() throws IOException {
        List<ExcelColumn<Object>> columns = List.of(
                ExcelColumn.<Object>builder("id").header("编号").valueType(Long.class).aliases("ID", "id").build(),
                ExcelColumn.<Object>builder("name").header("姓名").valueType(String.class).build());
        List<Cell> goodHeader = row(XlsxTestSupport.text("编号"), XlsxTestSupport.text("姓名"));
        List<Cell> goodData = row(XlsxTestSupport.number("1"), XlsxTestSupport.text("张三"));

        // 未知列（FAIL 为默认策略，这里显式写出以便阅读）
        byte[] unknown = xlsx("数据", List.of(
                row(XlsxTestSupport.text("编号"), XlsxTestSupport.text("姓名"), XlsxTestSupport.text("未知列")),
                row(XlsxTestSupport.number("1"), XlsxTestSupport.text("x"), XlsxTestSupport.text("多余的列"))));
        assertStructureError(unknown, ImportOptions.builder(columns)
                .unknownColumnPolicy(UnknownColumnPolicy.FAIL).build(), ExcelErrorCode.UNKNOWN_COLUMN);

        // 缺失声明列
        byte[] missing = xlsx("数据", List.of(
                row(XlsxTestSupport.text("编号")), row(XlsxTestSupport.number("1"))));
        assertStructureError(missing, ImportOptions.builder(columns).build(), ExcelErrorCode.COLUMN_MISSING);

        // 文件内重名列
        byte[] duplicate = xlsx("数据", List.of(
                row(XlsxTestSupport.text("编号"), XlsxTestSupport.text("编号")), goodData));
        assertStructureError(duplicate, ImportOptions.builder(columns).build(), ExcelErrorCode.DUPLICATE_COLUMN);

        // 表头顺序与声明顺序不一致：默认允许，打开 requireDeclarationOrder 后拒绝且不交付已匹配数据
        byte[] reordered = xlsx("数据", List.of(
                row(XlsxTestSupport.text("姓名"), XlsxTestSupport.text("编号")),
                row(XlsxTestSupport.text("张三"), XlsxTestSupport.number("1"))));
        assertStructureError(reordered, ImportOptions.builder(columns).requireDeclarationOrder(true).build(),
                ExcelErrorCode.COLUMN_ORDER_MISMATCH);
        List<ImportedRow> reorderedRows = new ArrayList<>();
        ImportResult reorderedResult = importer.importExcel(new ByteArrayInputStream(reordered),
                ImportOptions.builder(columns).build(), reorderedRows::add);
        assertThat(reorderedResult.successRows()).isEqualTo(1L);
        assertThat(reorderedRows.get(0).get("id", Long.class)).isEqualTo(1L);
        assertThat(reorderedRows.get(0).get("name", String.class)).isEqualTo("张三");

        // 表头行不存在（数据不足 headerRowNumber）
        byte[] tooShort = xlsx("数据", List.of(goodHeader));
        assertStructureError(tooShort, ImportOptions.builder(columns).headerRowNumber(3).build(),
                ExcelErrorCode.HEADER_ROW_MISSING);
        // 表头行全是空白文本
        byte[] blankHeader = xlsx("数据", List.of(
                row(XlsxTestSupport.text(""), XlsxTestSupport.text("")), goodData));
        assertStructureError(blankHeader, ImportOptions.builder(columns).build(), ExcelErrorCode.HEADER_ROW_MISSING);
        // 完全空的 Sheet
        assertStructureError(xlsx("数据", List.of()), ImportOptions.builder(columns).build(),
                ExcelErrorCode.HEADER_ROW_MISSING);

        // 指定 Sheet 名不存在、索引越界
        byte[] good = xlsx("数据", List.of(goodHeader, goodData));
        assertStructureError(good, ImportOptions.builder(columns).sheetName("不存在").build(),
                ExcelErrorCode.SHEET_NOT_FOUND);
        assertStructureError(good, ImportOptions.builder(columns).sheetIndex(3).build(),
                ExcelErrorCode.SHEET_NOT_FOUND);

        // IGNORE 策略忽略未知表头列，只声明列参与结果
        List<ImportedRow> ignoredRows = new ArrayList<>();
        ImportResult ignored = importer.importExcel(new ByteArrayInputStream(unknown),
                ImportOptions.builder(columns).unknownColumnPolicy(UnknownColumnPolicy.IGNORE).build(),
                ignoredRows::add);
        assertThat(ignored.errors()).isEmpty();
        assertThat(ignored.successRows()).isEqualTo(1L);
        assertThat(ignoredRows.get(0).get("name", String.class)).isEqualTo("x");

        // 表头之外的额外数据单元格：FAIL 立即失败、IGNORE 忽略
        byte[] dataBeyondHeader = xlsx("数据", List.of(goodHeader,
                row(XlsxTestSupport.number("1"), XlsxTestSupport.text("张三"), XlsxTestSupport.text("多出来的列"))));
        assertStructureError(dataBeyondHeader, ImportOptions.builder(columns).build(),
                ExcelErrorCode.UNKNOWN_COLUMN);
        List<ImportedRow> ignoreDataRows = new ArrayList<>();
        ImportResult ignoreData = importer.importExcel(new ByteArrayInputStream(dataBeyondHeader),
                ImportOptions.builder(columns).unknownColumnPolicy(UnknownColumnPolicy.IGNORE).build(),
                ignoreDataRows::add);
        assertThat(ignoreData.successRows()).isEqualTo(1L);
        assertThat(ignoreDataRows.get(0).get("id", Long.class)).isEqualTo(1L);

        // 通过别名（大小写不同的 ID）匹配表头
        List<ImportedRow> aliasRows = new ArrayList<>();
        ImportResult aliasResult = importer.importExcel(new ByteArrayInputStream(xlsx("数据", List.of(
                        row(XlsxTestSupport.text("ID"), XlsxTestSupport.text("姓名")), goodData))),
                ImportOptions.builder(columns).build(), aliasRows::add);
        assertThat(aliasResult.successRows()).isEqualTo(1L);
        assertThat(aliasRows.get(0).get("id", Long.class)).isEqualTo(1L);

        // 表头列数超限：在解析表头阶段即失败
        byte[] wideHeader = xlsx("数据", List.of(row(XlsxTestSupport.text("编号"), XlsxTestSupport.text("姓名"),
                XlsxTestSupport.text("多余")), goodData));
        assertStructureError(wideHeader, ImportOptions.builder(columns)
                        .limits(ExcelLimits.builder().maxColumns(2).build()).build(),
                ExcelErrorCode.COLUMN_LIMIT_EXCEEDED);

        // 指定表头行号：表头之前的内容（标题、说明）被忽略
        List<ImportedRow> headerRowRows = new ArrayList<>();
        ImportResult headerRowResult = importer.importExcel(new ByteArrayInputStream(xlsx("数据", List.of(
                        row(XlsxTestSupport.text("标题")), row(XlsxTestSupport.text("说明：本表为测试数据")),
                        goodHeader, goodData))),
                ImportOptions.builder(columns).headerRowNumber(3).build(), headerRowRows::add);
        assertThat(headerRowResult.successRows()).isEqualTo(1L);
        assertThat(headerRowRows.get(0).rowNumber()).isEqualTo(4);
        assertThat(headerRowRows.get(0).get("id", Long.class)).isEqualTo(1L);
    }

    /**
     * 逐行数据错误：必填缺失、类型错误、枚举未映射与日期非法按行收集；达到上限后只置截断标记。
     *
     * @throws IOException 生成工作簿失败
     */
    @Test
    void collectsRowErrorsUpToLimitAndKeepsExactValuesForSuccessfulRows() throws IOException {
        List<ExcelColumn<Object>> columns = List.of(
                ExcelColumn.<Object>builder("id").header("编号").valueType(Long.class).required().build(),
                ExcelColumn.<Object>builder("name").header("姓名").valueType(String.class).required().build(),
                ExcelColumn.<Object>builder("amount").header("金额").valueType(BigDecimal.class).build(),
                ExcelColumn.<Object>builder("qty").header("数量").valueType(Integer.class).build(),
                ExcelColumn.<Object>builder("status").header("状态").valueType(Status.class)
                        .enumMapping(statusMapping()).build(),
                ExcelColumn.<Object>builder("day").header("日期").valueType(LocalDate.class).build());
        byte[] workbook = xlsx("数据", List.of(
                row(XlsxTestSupport.text("编号"), XlsxTestSupport.text("姓名"), XlsxTestSupport.text("金额"),
                        XlsxTestSupport.text("数量"), XlsxTestSupport.text("状态"), XlsxTestSupport.text("日期")),
                // 第 2 行：编号不是整数
                row(XlsxTestSupport.text("A1"), XlsxTestSupport.text("张三"), XlsxTestSupport.text("12.5"),
                        XlsxTestSupport.text("3"), XlsxTestSupport.text("启用"), XlsxTestSupport.text("2024-01-02")),
                // 第 3 行：编号空、金额/数量/状态/日期均非法（数量带小数，验证整型不接受隐式取整）
                row(XlsxTestSupport.text(""), XlsxTestSupport.text("李四"), XlsxTestSupport.text("not-number"),
                        XlsxTestSupport.text("1.5"), XlsxTestSupport.text("未知"), XlsxTestSupport.text("not-a-date")),
                // 第 4 行：必填姓名为空文本
                row(XlsxTestSupport.number("3"), XlsxTestSupport.text(""), XlsxTestSupport.number("1"),
                        XlsxTestSupport.number("2"), XlsxTestSupport.text("启用"), XlsxTestSupport.text("2024-01-02")),
                // 第 5 行：成功；姓名前后空格保留，数字单元格金额保持原始十进制
                row(XlsxTestSupport.number("4"), XlsxTestSupport.text("  王五  "), XlsxTestSupport.number("123456789012345.67"),
                        XlsxTestSupport.number("2"), XlsxTestSupport.text("启用"), XlsxTestSupport.text("2024-01-02")),
                // 第 6 行：空行被默认忽略
                new ArrayList<>(),
                // 第 7 行：成功；大额金额以文本写出并精确还原
                row(XlsxTestSupport.number("5"), XlsxTestSupport.text("赵六"), XlsxTestSupport.text("12345678901234567890.1234"),
                        XlsxTestSupport.number("2"), XlsxTestSupport.text("启用"), XlsxTestSupport.text("2024-01-02"))));

        // 错误上限 3：第 3 行剩余错误被丢弃，只置 truncated
        List<ImportedRow> rows = new ArrayList<>();
        ImportResult capped = importer.importExcel(new ByteArrayInputStream(workbook),
                ImportOptions.builder(columns).maxErrors(3).build(), rows::add);
        assertThat(capped.sheetName()).isEqualTo("数据");
        assertThat(capped.sheetIndex()).isZero();
        assertThat(capped.totalRows()).isEqualTo(5L);
        assertThat(capped.successRows()).isEqualTo(2L);
        assertThat(capped.failedRows()).isEqualTo(3L);
        assertThat(capped.errorCount()).isEqualTo(3);
        assertThat(capped.truncated()).isTrue();
        assertThat(capped.errors()).extracting(RowError::rowNumber, RowError::columnId, RowError::errorCode)
                .containsExactly(
                        tuple(2, "id", "EXCEL_ROW_INVALID_NUMBER"),
                        tuple(3, "id", "EXCEL_ROW_REQUIRED_VALUE_MISSING"),
                        tuple(3, "amount", "EXCEL_ROW_INVALID_NUMBER"));
        RowError firstError = capped.errors().get(0);
        assertThat(firstError.sheetName()).isEqualTo("数据");
        assertThat(firstError.sheetIndex()).isZero();
        assertThat(firstError.columnIndex()).isZero();
        assertThat(firstError.messageKey()).isEqualTo(ExcelRowErrorCode.INVALID_NUMBER.messageKey());
        // 错误参数只含类型/原因等安全信息，不复制原始业务输入
        assertThat(firstError.args()).isNotEmpty();
        assertThat(firstError.args()).doesNotContain("A1", "not-number", "未知", "not-a-date");

        assertThat(rows).hasSize(2);
        ImportedRow row5 = rows.get(0);
        assertThat(row5.rowNumber()).isEqualTo(5);
        assertThat(row5.get("id", Long.class)).isEqualTo(4L);
        assertThat(row5.get("name", String.class)).isEqualTo("  王五  ");
        assertThat(row5.get("amount", BigDecimal.class)).isEqualTo(new BigDecimal("123456789012345.67"));
        assertThat(row5.get("status", Status.class)).isEqualTo(Status.ACTIVE);
        assertThat(row5.get("day", LocalDate.class)).isEqualTo(LocalDate.of(2024, 1, 2));
        ImportedRow row7 = rows.get(1);
        assertThat(row7.rowNumber()).isEqualTo(7);
        assertThat(row7.get("amount", BigDecimal.class)).isEqualTo(new BigDecimal("12345678901234567890.1234"));

        // 放宽上限后可看到第 3 行全部 5 个字段错误与第 4 行姓名的 1 个错误
        ImportResult full = importer.importExcel(new ByteArrayInputStream(workbook),
                ImportOptions.builder(columns).maxErrors(100).build(), r -> { });
        assertThat(full.errorCount()).isEqualTo(7);
        assertThat(full.truncated()).isFalse();
        assertThat(full.failedRows()).isEqualTo(3L);
        assertThat(full.errors()).extracting(RowError::rowNumber, RowError::columnId, RowError::errorCode)
                .containsExactly(
                        tuple(2, "id", "EXCEL_ROW_INVALID_NUMBER"),
                        tuple(3, "id", "EXCEL_ROW_REQUIRED_VALUE_MISSING"),
                        tuple(3, "amount", "EXCEL_ROW_INVALID_NUMBER"),
                        tuple(3, "qty", "EXCEL_ROW_INVALID_INTEGER"),
                        tuple(3, "status", "EXCEL_ROW_ENUM_NOT_MAPPED"),
                        tuple(3, "day", "EXCEL_ROW_INVALID_DATE"),
                        tuple(4, "name", "EXCEL_ROW_REQUIRED_VALUE_MISSING"));
        RowError statusError = full.errors().get(4);
        assertThat(statusError.messageKey()).isEqualTo(ExcelRowErrorCode.ENUM_NOT_MAPPED.messageKey());
        // 原始错误标签不回显到错误参数中
        assertThat(statusError.args()).doesNotContain("未知");

        // 上限为 0 时一条错误都不保留，但仍统计失败行并标记截断
        ImportResult none = importer.importExcel(new ByteArrayInputStream(workbook),
                ImportOptions.builder(columns).maxErrors(0).build(), r -> { });
        assertThat(none.errors()).isEmpty();
        assertThat(none.errorCount()).isZero();
        assertThat(none.truncated()).isTrue();
        assertThat(none.failedRows()).isEqualTo(3L);
        assertThat(none.successRows()).isEqualTo(2L);
    }

    /**
     * 默认不裁剪字符串，只有显式声明 trim 的列才裁剪；空行可通过开关决定是否跳过。
     *
     * @throws IOException 生成工作簿失败
     */
    @Test
    void trimsOnlyWhenColumnRequestsItAndHonoursIgnoreEmptyRowsSwitch() throws IOException {
        List<ExcelColumn<Object>> columns = List.of(
                ExcelColumn.<Object>builder("raw").header("原始").valueType(String.class).build(),
                ExcelColumn.<Object>builder("trimmed").header("裁剪").valueType(String.class).trim().build());
        byte[] workbook = xlsx("数据", List.of(
                row(XlsxTestSupport.text("原始"), XlsxTestSupport.text("裁剪")),
                row(XlsxTestSupport.text("  x  "), XlsxTestSupport.text("  y  "))));
        List<ImportedRow> rows = new ArrayList<>();
        importer.importExcel(new ByteArrayInputStream(workbook), ImportOptions.builder(columns).build(), rows::add);
        assertThat(rows.get(0).get("raw", String.class)).isEqualTo("  x  ");
        assertThat(rows.get(0).get("trimmed", String.class)).isEqualTo("y");

        // 不忽略空行时，空行作为一条数据行参与必填等校验并计入总行数
        List<ExcelColumn<Object>> requiredColumns = List.of(
                ExcelColumn.<Object>builder("id").header("编号").valueType(Long.class).required().build(),
                ExcelColumn.<Object>builder("name").header("姓名").valueType(String.class).build());
        byte[] withBlankRow = xlsx("数据", List.of(
                row(XlsxTestSupport.text("编号"), XlsxTestSupport.text("姓名")),
                new ArrayList<>(),
                row(XlsxTestSupport.number("1"), XlsxTestSupport.text("张三"))));

        List<ImportedRow> ignoredRows = new ArrayList<>();
        ImportResult ignored = importer.importExcel(new ByteArrayInputStream(withBlankRow),
                ImportOptions.builder(requiredColumns).build(), ignoredRows::add);
        assertThat(ignored.totalRows()).isEqualTo(1L);
        assertThat(ignored.errors()).isEmpty();
        assertThat(ignoredRows.get(0).rowNumber()).isEqualTo(3);

        List<ImportedRow> keptRows = new ArrayList<>();
        ImportResult kept = importer.importExcel(new ByteArrayInputStream(withBlankRow),
                ImportOptions.builder(requiredColumns).ignoreEmptyRows(false).build(), keptRows::add);
        assertThat(kept.totalRows()).isEqualTo(2L);
        assertThat(kept.successRows()).isEqualTo(1L);
        assertThat(kept.failedRows()).isEqualTo(1L);
        assertThat(kept.errors()).extracting(RowError::rowNumber, RowError::columnId, RowError::errorCode)
                .containsExactly(tuple(2, "id", "EXCEL_ROW_REQUIRED_VALUE_MISSING"));
    }

    /**
     * 公式与错误单元格：默认只读缓存值且不重算、无缓存/错误字面量拒绝、REJECT/AS_BLANK 策略生效。
     *
     * @throws IOException 生成工作簿失败
     */
    @Test
    void readsCachedFormulaValuesOnlyAndAppliesCellPolicies() throws IOException {
        List<ExcelColumn<Object>> columns = List.of(
                ExcelColumn.<Object>builder("v").header("值").valueType(String.class).build());
        byte[] workbook = xlsx("数据", List.of(
                row(XlsxTestSupport.text("值")),
                // 缓存值与公式计算结果故意不同，证明只读取缓存而不计算公式
                row(XlsxTestSupport.formulaNumber("1+1", "999")),
                row(XlsxTestSupport.formulaString("A1&\"x\"", "ax")),
                row(XlsxTestSupport.formulaNoCache("1+1")),
                row(XlsxTestSupport.formulaError("1/0", "#DIV/0!")),
                row(XlsxTestSupport.error("#N/A")),
                row(XlsxTestSupport.text("#REF!")),
                row(XlsxTestSupport.text("=1+1")),
                row(XlsxTestSupport.number("42")),
                row(XlsxTestSupport.bool(true)),
                row(XlsxTestSupport.text("  hi  "))));

        // 默认：CACHED_VALUE + ERROR REJECT
        List<ImportedRow> rows = new ArrayList<>();
        ImportResult result = importer.importExcel(new ByteArrayInputStream(workbook),
                ImportOptions.builder(columns).build(), rows::add);
        assertThat(result.totalRows()).isEqualTo(10L);
        assertThat(result.successRows()).isEqualTo(6L);
        assertThat(result.failedRows()).isEqualTo(4L);
        assertThat(result.truncated()).isFalse();
        assertThat(result.errors()).extracting(RowError::rowNumber, RowError::columnId, RowError::errorCode)
                .containsExactly(
                        tuple(4, "v", "EXCEL_ROW_FORMULA_CACHE_MISSING"),
                        tuple(5, "v", "EXCEL_ROW_ERROR_CELL_VALUE"),
                        tuple(6, "v", "EXCEL_ROW_ERROR_CELL_VALUE"),
                        tuple(7, "v", "EXCEL_ROW_ERROR_CELL_VALUE"));
        assertThat(rows).extracting(ImportedRow::rowNumber, r -> r.get("v", String.class))
                .containsExactly(
                        tuple(2, "999"),
                        tuple(3, "ax"),
                        tuple(8, "=1+1"),
                        tuple(9, "42"),
                        tuple(10, "true"),
                        tuple(11, "  hi  "));

        // 全部公式拒绝：有缓存与无缓存的公式单元格都按公式拒绝处理
        List<ImportedRow> rejectedRows = new ArrayList<>();
        ImportResult rejected = importer.importExcel(new ByteArrayInputStream(workbook),
                ImportOptions.builder(columns).formulaCellPolicy(FormulaCellPolicy.REJECT).build(),
                rejectedRows::add);
        assertThat(rejected.errors()).extracting(RowError::rowNumber, RowError::errorCode).containsExactly(
                tuple(2, "EXCEL_ROW_FORMULA_CELL_REJECTED"),
                tuple(3, "EXCEL_ROW_FORMULA_CELL_REJECTED"),
                tuple(4, "EXCEL_ROW_FORMULA_CELL_REJECTED"),
                tuple(5, "EXCEL_ROW_FORMULA_CELL_REJECTED"),
                tuple(6, "EXCEL_ROW_ERROR_CELL_VALUE"),
                tuple(7, "EXCEL_ROW_ERROR_CELL_VALUE"));
        assertThat(rejectedRows).hasSize(4);

        // 错误单元格按空白处理：错误字面量、带错误缓存值的公式均不交付值，可选列不记错误
        List<ImportedRow> blankRows = new ArrayList<>();
        ImportResult blanked = importer.importExcel(new ByteArrayInputStream(workbook),
                ImportOptions.builder(columns).errorCellPolicy(ErrorCellPolicy.AS_BLANK).build(),
                blankRows::add);
        assertThat(blanked.errors()).extracting(RowError::rowNumber, RowError::errorCode)
                .containsExactly(tuple(4, "EXCEL_ROW_FORMULA_CACHE_MISSING"));
        assertThat(blanked.successRows()).isEqualTo(9L);
        assertThat(blanked.failedRows()).isEqualTo(1L);
        assertThat(blanked.totalRows()).isEqualTo(10L);
        // 第 2、3、5、6、7、8、9、10、11 行成功；错误/无缓存单元格读出 null
        assertThat(blankRows.stream().map(ImportedRow::rowNumber).toList())
                .containsExactly(2, 3, 5, 6, 7, 8, 9, 10, 11);
        assertThat(blankRows.get(2).get("v")).isNull();
        assertThat(blankRows.get(3).get("v")).isNull();
        assertThat(blankRows.get(4).get("v")).isNull();
        assertThat(blankRows.get(5).get("v", String.class)).isEqualTo("=1+1");
    }

    /**
     * 日期序列与文本日期的换算只依赖显式时区：1900 闰年兼容、1904 日期系统、虚构闰日拒绝、
     * 瞬时类型必须带偏移；结果不随 JVM 默认时区改变。
     *
     * @throws IOException 生成工作簿失败
     */
    @Test
    void convertsDateSerialAndOffsetTextIndependentOfJvmDefaultZone() throws IOException {
        List<ExcelColumn<Object>> columns = List.of(
                ExcelColumn.<Object>builder("day").header("日期").valueType(LocalDate.class).build(),
                ExcelColumn.<Object>builder("time").header("时间").valueType(LocalDateTime.class).build(),
                ExcelColumn.<Object>builder("instant").header("瞬时").valueType(Instant.class).build());
        byte[] workbook = xlsx("数据", List.of(
                row(XlsxTestSupport.text("日期"), XlsxTestSupport.text("时间"), XlsxTestSupport.text("瞬时")),
                row(XlsxTestSupport.dateSerial("45292"), XlsxTestSupport.dateSerial("45292.5"),
                        XlsxTestSupport.text("2024-03-05T15:30:15Z")),
                row(XlsxTestSupport.dateSerial("59"), XlsxTestSupport.dateSerial("61.25"),
                        XlsxTestSupport.text("2024-03-05T23:30:15+08:00")),
                // 1900 虚构闰日 60、1900 系统序列 0、无偏移的瞬时文本都必须拒绝
                row(XlsxTestSupport.dateSerial("60"), XlsxTestSupport.dateSerial("0"),
                        XlsxTestSupport.text("2024-03-05T23:30:15")),
                row(XlsxTestSupport.dateSerial("61"), XlsxTestSupport.dateSerial("45292.5"),
                        XlsxTestSupport.text("2024-03-05T23:30:15+08:00"))));

        TimeZone original = TimeZone.getDefault();
        try {
            List<ImportedRow> shanghaiRows = readDates(workbook, columns, SHANGHAI);
            assertDateRows(shanghaiRows);
            List<RowError> shanghaiErrors = dateErrors(workbook, columns, SHANGHAI);

            // 切换到另一个 JVM 默认时区并用另一显式时区读取：本地日期/瞬时结果与错误码保持一致
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"));
            List<ImportedRow> losAngelesRows = readDates(workbook, columns, SHANGHAI);
            List<ImportedRow> utcRows = readDates(workbook, columns, UTC);
            assertThat(losAngelesRows).extracting(ImportedRow::rowNumber, r -> r.get("day", LocalDate.class),
                            r -> r.get("time", LocalDateTime.class), r -> r.get("instant", Instant.class))
                    .containsExactly(
                            tuple(2, LocalDate.of(2024, 1, 1), LocalDateTime.of(2024, 1, 1, 12, 0),
                                    Instant.parse("2024-03-05T15:30:15Z")),
                            tuple(3, LocalDate.of(1900, 2, 28), LocalDateTime.of(1900, 3, 1, 6, 0),
                                    Instant.parse("2024-03-05T15:30:15Z")),
                            tuple(5, LocalDate.of(1900, 3, 1), LocalDateTime.of(2024, 1, 1, 12, 0),
                                    Instant.parse("2024-03-05T15:30:15Z")));
            assertThat(utcRows).hasSize(losAngelesRows.size());
            for (int i = 0; i < utcRows.size(); i++) {
                assertThat(utcRows.get(i).get("day", LocalDate.class)).isEqualTo(losAngelesRows.get(i).get("day", LocalDate.class));
                assertThat(utcRows.get(i).get("time", LocalDateTime.class)).isEqualTo(losAngelesRows.get(i).get("time", LocalDateTime.class));
                assertThat(utcRows.get(i).get("instant", Instant.class)).isEqualTo(losAngelesRows.get(i).get("instant", Instant.class));
            }
            assertThat(dateErrors(workbook, columns, UTC)).extracting(RowError::rowNumber, RowError::columnId,
                            RowError::errorCode)
                    .containsExactly(tuple(4, "day", "EXCEL_ROW_INVALID_DATE"),
                            tuple(4, "time", "EXCEL_ROW_INVALID_DATE"),
                            tuple(4, "instant", "EXCEL_ROW_INVALID_DATE"));
            assertThat(shanghaiErrors).extracting(RowError::rowNumber, RowError::columnId, RowError::errorCode)
                    .containsExactly(tuple(4, "day", "EXCEL_ROW_INVALID_DATE"),
                            tuple(4, "time", "EXCEL_ROW_INVALID_DATE"),
                            tuple(4, "instant", "EXCEL_ROW_INVALID_DATE"));

            // 1904 日期系统：序列 0 为 1904-01-01，序列 43830 为 2024-01-01
            byte[] workbook1904 = new XlsxTestSupport.Workbook().date1904().sheet("数据", List.of(
                    row(XlsxTestSupport.text("日期"), XlsxTestSupport.text("时间")),
                    row(XlsxTestSupport.dateSerial("0"), XlsxTestSupport.dateSerial("43830.5")),
                    row(XlsxTestSupport.dateSerial("43830"), XlsxTestSupport.dateSerial("1.25")))).bytes();
            List<ExcelColumn<Object>> twoColumns = List.of(
                    ExcelColumn.<Object>builder("day").header("日期").valueType(LocalDate.class).build(),
                    ExcelColumn.<Object>builder("time").header("时间").valueType(LocalDateTime.class).build());
            List<ImportedRow> rows1904 = new ArrayList<>();
            ImportResult result1904 = importer.importExcel(new ByteArrayInputStream(workbook1904),
                    ImportOptions.builder(twoColumns).zoneId(UTC).build(), rows1904::add);
            assertThat(result1904.successRows()).isEqualTo(2L);
            assertThat(result1904.errors()).isEmpty();
            assertThat(rows1904).extracting(r -> r.get("day", LocalDate.class), r -> r.get("time", LocalDateTime.class))
                    .containsExactly(
                            tuple(LocalDate.of(1904, 1, 1), LocalDateTime.of(2024, 1, 1, 12, 0)),
                            tuple(LocalDate.of(2024, 1, 1), LocalDateTime.of(1904, 1, 2, 6, 0)));
        } finally {
            TimeZone.setDefault(original);
        }
    }

    /**
     * 验证 UTF-8 与 UTF-16LE/BE（含/不含 BOM）的合法工作簿都能被预检、1904 日期识别与引擎正常读取。
     *
     * @throws IOException 生成工作簿失败
     */
    @Test
    void importsLegitimateUtf8AndUtf16WorkbooksWithAndWithoutBom() throws IOException {
        List<ExcelColumn<Object>> columns = List.of(
                ExcelColumn.<Object>builder("day").header("日期").valueType(LocalDate.class).build(),
                ExcelColumn.<Object>builder("time").header("时间").valueType(LocalDateTime.class).build());
        for (Charset charset : List.of(StandardCharsets.UTF_8, StandardCharsets.UTF_16LE,
                StandardCharsets.UTF_16BE)) {
            for (boolean bom : new boolean[]{false, true}) {
                byte[] workbook = new XlsxTestSupport.Workbook().date1904()
                        .xmlEncoding(charset, bom)
                        .sheet("数据", List.of(
                                row(XlsxTestSupport.text("日期"), XlsxTestSupport.text("时间")),
                                row(XlsxTestSupport.dateSerial("0"), XlsxTestSupport.dateSerial("43830.5"))))
                        .bytes();
                List<ImportedRow> rows = new ArrayList<>();
                ImportResult result = importer.importExcel(new ByteArrayInputStream(workbook),
                        ImportOptions.builder(columns).zoneId(UTC).build(), rows::add);
                assertThat(result.successRows()).as("charset=%s bom=%s", charset, bom).isEqualTo(1L);
                assertThat(result.errors()).as("charset=%s bom=%s", charset, bom).isEmpty();
                assertThat(rows).hasSize(1);
                assertThat(rows.get(0).get("day", LocalDate.class)).isEqualTo(LocalDate.of(1904, 1, 1));
                assertThat(rows.get(0).get("time", LocalDateTime.class))
                        .isEqualTo(LocalDateTime.of(2024, 1, 1, 12, 0));
            }
        }
    }

    /**
     * 验证超大正负指数与 int 边界指数按整型错误上报，不会触发超大整数分配或溢出绕过。
     *
     * @throws IOException 生成工作簿失败
     */
    @Test
    void reportsInvalidIntegerForHugeExponentWithoutAllocatingHugeIntegers() throws IOException {
        List<ExcelColumn<Object>> columns = List.of(
                ExcelColumn.<Object>builder("id").header("编号").valueType(Long.class).build(),
                ExcelColumn.<Object>builder("qty").header("数量").valueType(Integer.class).build());
        byte[] workbook = xlsx("数据", List.of(
                row(XlsxTestSupport.text("编号"), XlsxTestSupport.text("数量")),
                row(XlsxTestSupport.text("1e1000000000"), XlsxTestSupport.text("1e1000000000")),
                row(XlsxTestSupport.text("1e-1000000000"), XlsxTestSupport.text("1e-1000000000")),
                row(XlsxTestSupport.text("1e2147483647"), XlsxTestSupport.text("1e2147483647"))));
        List<ImportedRow> rows = new ArrayList<>();
        ImportResult result = importer.importExcel(new ByteArrayInputStream(workbook),
                ImportOptions.builder(columns).build(), rows::add);
        assertThat(rows).isEmpty();
        assertThat(result.successRows()).isZero();
        assertThat(result.failedRows()).isEqualTo(3L);
        assertThat(result.errorCount()).isEqualTo(6);
        assertThat(result.errors()).extracting(RowError::rowNumber, RowError::columnId, RowError::errorCode)
                .containsExactly(
                        tuple(2, "id", "EXCEL_ROW_INVALID_INTEGER"),
                        tuple(2, "qty", "EXCEL_ROW_INVALID_INTEGER"),
                        tuple(3, "id", "EXCEL_ROW_INVALID_INTEGER"),
                        tuple(3, "qty", "EXCEL_ROW_INVALID_INTEGER"),
                        tuple(4, "id", "EXCEL_ROW_INVALID_INTEGER"),
                        tuple(4, "qty", "EXCEL_ROW_INVALID_INTEGER"));
    }

    /**
     * 读取日期测试工作簿并收集成功行。
     *
     * @param workbook xlsx 字节
     * @param columns 列声明
     * @param zone 显式时区
     * @return 成功行
     */
    private List<ImportedRow> readDates(byte[] workbook, List<ExcelColumn<Object>> columns, ZoneId zone) {
        List<ImportedRow> rows = new ArrayList<>();
        importer.importExcel(new ByteArrayInputStream(workbook),
                ImportOptions.builder(columns).zoneId(zone).build(), rows::add);
        return rows;
    }

    /**
     * 读取日期测试工作簿并返回行错误。
     *
     * @param workbook xlsx 字节
     * @param columns 列声明
     * @param zone 显式时区
     * @return 行错误列表
     */
    private List<RowError> dateErrors(byte[] workbook, List<ExcelColumn<Object>> columns, ZoneId zone) {
        return importer.importExcel(new ByteArrayInputStream(workbook),
                ImportOptions.builder(columns).zoneId(zone).build(), r -> { }).errors();
    }

    /**
     * 断言上海时区下的日期读取结果。
     *
     * @param rows 成功行
     */
    private static void assertDateRows(List<ImportedRow> rows) {
        assertThat(rows).hasSize(3);
        assertThat(rows.get(0).get("day", LocalDate.class)).isEqualTo(LocalDate.of(2024, 1, 1));
        assertThat(rows.get(0).get("time", LocalDateTime.class)).isEqualTo(LocalDateTime.of(2024, 1, 1, 12, 0));
        assertThat(rows.get(0).get("instant", Instant.class)).isEqualTo(Instant.parse("2024-03-05T15:30:15Z"));
        assertThat(rows.get(1).get("day", LocalDate.class)).isEqualTo(LocalDate.of(1900, 2, 28));
        assertThat(rows.get(1).get("time", LocalDateTime.class)).isEqualTo(LocalDateTime.of(1900, 3, 1, 6, 0));
        assertThat(rows.get(1).get("instant", Instant.class)).isEqualTo(Instant.parse("2024-03-05T15:30:15Z"));
        assertThat(rows.get(2).rowNumber()).isEqualTo(5);
    }
}
