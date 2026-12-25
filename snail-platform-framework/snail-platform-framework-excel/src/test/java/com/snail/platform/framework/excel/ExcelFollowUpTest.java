package com.snail.platform.framework.excel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.snail.platform.framework.excel.XlsxTestSupport.Cell;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.snail.platform.framework.excel.XlsxTestSupport.number;
import static com.snail.platform.framework.excel.XlsxTestSupport.text;

/**
 * 后续闭环测试：调用方托管文件导入、显式列索引绑定、导入错误报告 xlsx 导出与新增结构/资源上限。
 * 全部使用真实 xlsx/OOXML 字节进行导出、回读或预检断言，不依赖数据库、网络或真实业务场景。
 */
class ExcelFollowUpTest {

    /** 被测导出入口。 */
    private final ExcelExporter exporter = new ExcelExporter();
    /** 被测导入入口。 */
    private final ExcelImporter importer = new ExcelImporter();
    /** 被测错误报告导出入口。 */
    private final ExcelErrorReportExporter reportExporter = new ExcelErrorReportExporter();

    /**
     * 构造一行单元格。
     *
     * @param cells 按列顺序排列的单元格
     * @return 可变行列表
     */
    private static List<Cell> row(Cell... cells) {
        return new ArrayList<>(Arrays.asList(cells));
    }

    /**
     * 用真实导出器生成单 Sheet 工作簿字节。
     *
     * @param sheetName Sheet 名称
     * @param columns 列定义
     * @param rows 行数据
     * @return xlsx 字节
     */
    private byte[] exportBytes(String sheetName, List<ExcelColumn<?>> columns, List<Object[]> rows) {
        ExportSheet<Object[]> sheet = ExportSheet.<Object[]>builder(sheetName, columns,
                (pageIndex, pageSize) -> pageIndex == 0 ? rows : List.<Object[]>of()).build();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        exporter.export(out, ExportOptions.builder(sheet).build());
        return out.toByteArray();
    }

    /**
     * 构造单列 Long 导出/导入列定义，供多个用例复用。
     *
     * @return 列定义列表
     */
    private static List<ExcelColumn<?>> idColumns() {
        ExcelColumn<Object[]> id = ExcelColumn.<Object[]>builder("id").header("编号").valueType(Long.class)
                .valueExtractor(row -> row[0]).build();
        return List.of(id);
    }

    /**
     * 构造导入用单列 Long 列定义。
     *
     * @return 列定义列表
     */
    private static List<ExcelColumn<?>> importIdColumns() {
        return List.of(ExcelColumn.<Object>builder("id").header("编号").valueType(Long.class).build());
    }

    // ------------------------------------------------------------------ (1) Path 重载所有权

    /**
     * 校验调用方临时文件入口：成功、坏文件与超限三种情况下都不删除、不改写调用方文件，
     * 同时 Path 入口仍执行输入大小上限。
     *
     * @param tempDir JUnit 临时目录
     * @throws IOException 测试文件读写失败
     */
    @Test
    void importsCallerManagedPathWithoutDeletingOrModifyingIt(@TempDir Path tempDir) throws IOException {
        Path file = tempDir.resolve("caller-managed.xlsx");
        byte[] xlsx = exportBytes("数据", idColumns(),
                List.of(new Object[]{1001L}, new Object[]{1002L}));
        Files.write(file, xlsx);
        FileTime fixedTime = FileTime.fromMillis(1_700_000_000_000L);
        Files.setLastModifiedTime(file, fixedTime);
        byte[] before = Files.readAllBytes(file);

        List<ImportedRow> rows = new ArrayList<>();
        ImportResult result = importer.importExcel(file, ImportOptions.builder(importIdColumns()).build(), rows::add);
        assertThat(result.totalRows()).isEqualTo(2L);
        assertThat(result.successRows()).isEqualTo(2L);
        assertThat(result.failedRows()).isZero();
        assertThat(rows.stream().map(row -> row.get("id", Long.class)).toList())
                .containsExactly(1001L, 1002L);
        assertCallerFileUnchanged(file, before, fixedTime);

        // 坏文件经 Path 入口导入仍失败，但不得被清理或改写
        Path bad = tempDir.resolve("caller-bad.xlsx");
        byte[] invalid = "not a zip".getBytes(StandardCharsets.UTF_8);
        Files.write(bad, invalid);
        Files.setLastModifiedTime(bad, fixedTime);
        ExcelImportException invalidError = catchThrowableOfType(
                () -> importer.importExcel(bad, ImportOptions.builder(importIdColumns()).build(), rows::add),
                ExcelImportException.class);
        assertThat(invalidError).isNotNull();
        assertThat(invalidError.getErrorCode()).isEqualTo(ExcelErrorCode.INVALID_FILE);
        assertCallerFileUnchanged(bad, invalid, fixedTime);

        // Path 入口同样执行 maxInputBytes，超限时不删除文件
        ExcelLimits small = ExcelLimits.builder().maxInputBytes(32).build();
        ExcelImportException tooLarge = catchThrowableOfType(
                () -> importer.importExcel(file, ImportOptions.builder(importIdColumns()).limits(small).build(),
                        rows::add),
                ExcelImportException.class);
        assertThat(tooLarge).isNotNull();
        assertThat(tooLarge.getErrorCode()).isEqualTo(ExcelErrorCode.INPUT_TOO_LARGE);
        assertCallerFileUnchanged(file, before, fixedTime);
        assertThat(Files.list(tempDir)).hasSize(2);
    }

    /**
     * 断言调用方管理的文件仍存在、内容字节一致且修改时间未变。
     *
     * @param file 调用方文件
     * @param expectedBytes 导入前字节
     * @param expectedTime 导入前修改时间
     * @throws IOException 读取失败
     */
    private static void assertCallerFileUnchanged(Path file, byte[] expectedBytes, FileTime expectedTime)
            throws IOException {
        assertThat(Files.exists(file)).isTrue();
        assertThat(Files.readAllBytes(file)).isEqualTo(expectedBytes);
        assertThat(Files.getLastModifiedTime(file).toMillis()).isEqualTo(expectedTime.toMillis());
    }

    // ------------------------------------------------------------------ (2) 显式列索引

    /**
     * 显式列索引优先于同名列文本匹配：id 列显式绑定 B 列（别名为“编号”），A 列的“订单号”由另一个
     * 未绑定列按文本读取；未绑定列继续按表头文本匹配，空表头位置仍可按显式索引读取。
     *
     * @throws IOException 测试工作簿写失败
     */
    @Test
    void bindsExplicitColumnIndexFirstAndFallsBackToHeaderNames(@TempDir Path tempDir) throws IOException {
        List<ExcelColumn<?>> columns = List.of(
                ExcelColumn.<Object>builder("id").header("内部编号").aliases("编号").columnIndex(1)
                        .valueType(Long.class).build(),
                ExcelColumn.<Object>builder("orderNo").header("订单号").valueType(String.class).build(),
                ExcelColumn.<Object>builder("qty").header("数量").valueType(Integer.class).build());
        byte[] xlsx = new XlsxTestSupport.Workbook().sheet("数据", List.of(
                row(text("订单号"), text("编号"), text("数量")),
                row(text("ORD-1"), number("1001"), number("5")))).bytes();
        List<ImportedRow> rows = new ArrayList<>();
        ImportResult result = importer.importExcel(new ByteArrayInputStream(xlsx),
                ImportOptions.builder(columns).tempDirectory(tempDir).build(), rows::add);
        assertThat(result.errors()).isEmpty();
        assertThat(result.successRows()).isEqualTo(1L);
        assertThat(rows).hasSize(1);
        ImportedRow row = rows.get(0);
        assertThat(row.get("id", Long.class)).isEqualTo(1001L);
        assertThat(row.get("orderNo", String.class)).isEqualTo("ORD-1");
        assertThat(row.get("qty", Integer.class)).isEqualTo(5);
        assertThat(Files.list(tempDir)).isEmpty();

        // 显式索引位置允许空表头，值仍从该物理列读取
        List<ExcelColumn<?>> blankHeaderColumns = List.of(
                ExcelColumn.<Object>builder("qty").header("数量").columnIndex(0).valueType(Integer.class).build(),
                ExcelColumn.<Object>builder("id").header("编号").columnIndex(1).valueType(Long.class).build());
        byte[] blankHeader = new XlsxTestSupport.Workbook().sheet("数据", List.of(
                row(text("数量")),
                row(number("5"), number("1001")))).bytes();
        List<ImportedRow> blankRows = new ArrayList<>();
        ImportResult blankResult = importer.importExcel(new ByteArrayInputStream(blankHeader),
                ImportOptions.builder(blankHeaderColumns).build(), blankRows::add);
        assertThat(blankResult.errors()).isEmpty();
        assertThat(blankRows).hasSize(1);
        assertThat(blankRows.get(0).get("qty", Integer.class)).isEqualTo(5);
        assertThat(blankRows.get(0).get("id", Long.class)).isEqualTo(1001L);
    }

    /**
     * 显式列索引位置的非空表头不属于该列声明时立即结构失败且零回调；重复/越界的显式索引在配置期被拒绝。
     *
     * @throws IOException 测试工作簿写失败
     */
    @Test
    void rejectsMismatchedExplicitHeaderTextAndInvalidIndexConfiguration() throws IOException {
        List<ExcelColumn<?>> columns = List.of(
                ExcelColumn.<Object>builder("id").header("编号").columnIndex(1).valueType(Long.class).build(),
                ExcelColumn.<Object>builder("qty").header("数量").valueType(Integer.class).build());
        byte[] xlsx = new XlsxTestSupport.Workbook().sheet("数据", List.of(
                row(text("数量"), text("其他")),
                row(number("5"), number("1001")))).bytes();
        List<ImportedRow> rows = new ArrayList<>();
        ExcelImportException error = catchThrowableOfType(
                () -> importer.importExcel(new ByteArrayInputStream(xlsx), ImportOptions.builder(columns).build(),
                        rows::add),
                ExcelImportException.class);
        assertThat(error).isNotNull();
        assertThat(error.getErrorCode()).isEqualTo(ExcelErrorCode.COLUMN_HEADER_MISMATCH);
        assertThat(error.getArgs()).containsExactly("id");
        assertThat(rows).isEmpty();

        ExcelColumn<Object> first = ExcelColumn.<Object>builder("a").header("A").columnIndex(0).build();
        ExcelColumn<Object> second = ExcelColumn.<Object>builder("b").header("B").columnIndex(0).build();
        assertThatThrownBy(() -> ImportOptions.builder(List.of(first, second)).build())
                .isInstanceOf(IllegalArgumentException.class);
        ExcelColumn<Object> beyond = ExcelColumn.<Object>builder("far").header("远").columnIndex(2).build();
        assertThatThrownBy(() -> ImportOptions.builder(List.of(beyond))
                .limits(ExcelLimits.builder().maxColumns(2).build()).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ExcelColumn.builder("negative").header("负").columnIndex(-1).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ExcelColumn.builder("absolute")
                .header("越界").columnIndex(ExcelLimits.ABSOLUTE_MAX_COLUMNS).build())
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ------------------------------------------------------------------ (3) 错误报告 xlsx

    /**
     * 从真实带错导入结果生成错误报告 xlsx 并回读验证：汇总统计、截断标记、明细定位/错误码/消息 key/
     * 安全参数保真，且恶意工作表名称经过与普通导出相同的注入转义；REJECT 策略与行上限同样生效。
     *
     * @param tempDir JUnit 临时目录
     * @throws IOException 测试工作簿写失败
     */
    @Test
    void exportsErrorReportXlsxWithSafeArgsTruncationAndSharedSafety(@TempDir Path tempDir) throws IOException {
        List<ExcelColumn<?>> sourceColumns = List.of(
                ExcelColumn.<Object>builder("id").header("编号").valueType(Long.class).required().build(),
                ExcelColumn.<Object>builder("name").header("姓名").valueType(String.class).build());
        String riskySheetName = "=恶意表格";
        byte[] source = new XlsxTestSupport.Workbook().sheet(riskySheetName, List.of(
                row(text("编号"), text("姓名")),
                row(text("bad"), text("张三")),
                row(text(""), text("李四")),
                row(text("bad2"), text("王五")))).bytes();
        List<ImportedRow> imported = new ArrayList<>();
        ImportResult result = importer.importExcel(new ByteArrayInputStream(source),
                ImportOptions.builder(sourceColumns).maxErrors(2).build(), imported::add);
        assertThat(result.totalRows()).isEqualTo(3L);
        assertThat(result.successRows()).isZero();
        assertThat(result.failedRows()).isEqualTo(3L);
        assertThat(result.truncated()).isTrue();
        assertThat(result.errorCount()).isEqualTo(2);
        assertThat(result.errors()).hasSize(2);
        assertThat(imported).isEmpty();
        assertThat(result.errors().get(0).errorCode()).isEqualTo(ExcelRowErrorCode.INVALID_NUMBER.code());
        assertThat(result.errors().get(1).errorCode()).isEqualTo(ExcelRowErrorCode.REQUIRED_VALUE_MISSING.code());
        for (RowError error : result.errors()) {
            assertThat(error.sheetName()).isEqualTo(riskySheetName);
            assertThat(error.columnId()).isEqualTo("id");
            assertThat(error.columnIndex()).isZero();
            assertThat(error.args()).allMatch(arg -> !String.valueOf(arg).contains("bad")
                    && !String.valueOf(arg).contains("李四") && !String.valueOf(arg).contains("王五"));
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ExportResult exportResult = reportExporter.exportErrors(result, out,
                ErrorReportOptions.builder().tempDirectory(tempDir).build());
        assertThat(exportResult.sheetNames()).containsExactly("导入汇总", "错误明细");
        assertThat(exportResult.totalRows()).isEqualTo(3L);
        assertThat(Files.list(tempDir)).isEmpty();
        byte[] report = out.toByteArray();
        assertThat(report).isNotEmpty();

        // 回读汇总 Sheet
        List<ExcelColumn<?>> summaryColumns = List.of(
                ExcelColumn.<Object>builder("sheetName").header("Sheet名称").valueType(String.class).build(),
                ExcelColumn.<Object>builder("sheetIndex").header("Sheet索引").valueType(Integer.class).build(),
                ExcelColumn.<Object>builder("totalRows").header("总行数").valueType(Long.class).build(),
                ExcelColumn.<Object>builder("successRows").header("成功行数").valueType(Long.class).build(),
                ExcelColumn.<Object>builder("failedRows").header("失败行数").valueType(Long.class).build(),
                ExcelColumn.<Object>builder("errorCount").header("已收集错误数").valueType(Integer.class).build(),
                ExcelColumn.<Object>builder("errorTruncated").header("错误是否截断").valueType(Boolean.class).build());
        List<ImportedRow> summaryRows = new ArrayList<>();
        ImportResult summaryImport = importer.importExcel(new ByteArrayInputStream(report),
                ImportOptions.builder(summaryColumns).sheetIndex(0).build(), summaryRows::add);
        assertThat(summaryImport.errors()).isEmpty();
        assertThat(summaryRows).hasSize(1);
        ImportedRow summary = summaryRows.get(0);
        assertThat(summary.get("sheetName", String.class)).isEqualTo("'" + riskySheetName);
        assertThat(summary.get("sheetIndex", Integer.class)).isZero();
        assertThat(summary.get("totalRows", Long.class)).isEqualTo(3L);
        assertThat(summary.get("successRows", Long.class)).isZero();
        assertThat(summary.get("failedRows", Long.class)).isEqualTo(3L);
        assertThat(summary.get("errorCount", Integer.class)).isEqualTo(2);
        assertThat(summary.get("errorTruncated", Boolean.class)).isTrue();

        // 回读错误明细 Sheet：定位、错误码、消息 key、安全参数与截断标记与 ImportResult 一致
        List<ExcelColumn<?>> detailColumns = reportDetailColumns();
        List<ImportedRow> detailRows = new ArrayList<>();
        ImportResult detailImport = importer.importExcel(new ByteArrayInputStream(report),
                ImportOptions.builder(detailColumns).sheetName("错误明细").build(), detailRows::add);
        assertThat(detailImport.errors()).isEmpty();
        assertThat(detailRows).hasSize(2);
        for (int i = 0; i < detailRows.size(); i++) {
            RowError original = result.errors().get(i);
            ImportedRow detail = detailRows.get(i);
            assertThat(detail.get("sheetName", String.class)).isEqualTo("'" + riskySheetName);
            assertThat(detail.get("sheetIndex", Integer.class)).isZero();
            assertThat(detail.get("rowNumber", Integer.class)).isEqualTo(original.rowNumber());
            assertThat(detail.get("columnId", String.class)).isEqualTo(original.columnId());
            assertThat(detail.get("columnIndex", Integer.class)).isEqualTo(original.columnIndex());
            assertThat(detail.get("errorCode", String.class)).isEqualTo(original.errorCode());
            assertThat(detail.get("messageKey", String.class)).isEqualTo(original.messageKey());
            assertThat(detail.get("argCount", Integer.class)).isEqualTo(original.args().size());
            // 无安全参数时报告写出空文本单元格，按框架“空文本视为空值”的导入语义回读为 null
            String expectedArgs = renderArgs(original);
            assertThat(detail.get("args", String.class)).isEqualTo(expectedArgs.isEmpty() ? null : expectedArgs);
            assertThat(detail.get("resultTruncated", Boolean.class)).isTrue();
        }
        assertThat(detailRows.get(0).get("rowNumber", Integer.class)).isEqualTo(2);
        assertThat(detailRows.get(1).get("rowNumber", Integer.class)).isEqualTo(3);
        assertThat(detailRows.get(0).get("errorCode", String.class))
                .isEqualTo(ExcelRowErrorCode.INVALID_NUMBER.code());

        // REJECT 策略与管理导出共用同一注入防护：恶意 Sheet 名触发拒绝且目标流无半成品
        ByteArrayOutputStream rejectedOut = new ByteArrayOutputStream();
        ExcelExportException rejected = catchThrowableOfType(
                () -> reportExporter.exportErrors(result, rejectedOut,
                        ErrorReportOptions.builder().formulaInjectionPolicy(FormulaInjectionPolicy.REJECT).build()),
                ExcelExportException.class);
        assertThat(rejected).isNotNull();
        assertThat(rejected.getErrorCode()).isEqualTo(ExcelErrorCode.FORMULA_INJECTION_REJECTED);
        assertThat(rejectedOut.size()).isZero();

        // 资源上限同样生效：明细行超出 maxRows 时拒绝导出
        ByteArrayOutputStream limitedOut = new ByteArrayOutputStream();
        ExcelExportException limited = catchThrowableOfType(
                () -> reportExporter.exportErrors(result, limitedOut,
                        ErrorReportOptions.builder().limits(ExcelLimits.builder().maxRows(1).build()).build()),
                ExcelExportException.class);
        assertThat(limited).isNotNull();
        assertThat(limited.getErrorCode()).isEqualTo(ExcelErrorCode.ROW_LIMIT_EXCEEDED);
        assertThat(limitedOut.size()).isZero();
        assertThat(Files.list(tempDir)).isEmpty();
    }

    /**
     * 无行错误的导入结果也能导出报告：汇总保留统计与未截断，错误明细仅有表头且回读为 0 行。
     *
     * @throws IOException 测试工作簿写失败
     */
    @Test
    void exportsHeaderOnlyErrorDetailForCleanImportResult() throws IOException {
        List<ExcelColumn<?>> sourceColumns = List.of(
                ExcelColumn.<Object>builder("id").header("编号").valueType(Long.class).build());
        byte[] source = new XlsxTestSupport.Workbook().sheet("数据", List.of(
                row(text("编号")),
                row(number("1")))).bytes();
        ImportResult clean = importer.importExcel(new ByteArrayInputStream(source),
                ImportOptions.builder(sourceColumns).build(), row -> { });
        assertThat(clean.errors()).isEmpty();
        assertThat(clean.successRows()).isEqualTo(1L);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ExportResult exportResult = reportExporter.exportErrors(clean, out);
        assertThat(exportResult.totalRows()).isEqualTo(1L);
        List<ImportedRow> summaryRows = new ArrayList<>();
        importer.importExcel(new ByteArrayInputStream(out.toByteArray()),
                ImportOptions.builder(reportSummaryColumns()).sheetName("导入汇总").build(), summaryRows::add);
        assertThat(summaryRows).hasSize(1);
        assertThat(summaryRows.get(0).get("errorCount", Integer.class)).isZero();
        assertThat(summaryRows.get(0).get("errorTruncated", Boolean.class)).isFalse();
        List<ImportedRow> details = new ArrayList<>();
        ImportResult detailImport = importer.importExcel(new ByteArrayInputStream(out.toByteArray()),
                ImportOptions.builder(reportDetailColumns()).sheetName("错误明细").build(), details::add);
        assertThat(detailImport.errors()).isEmpty();
        assertThat(details).isEmpty();
    }

    /**
     * 报告“导入汇总”表头列契约。
     *
     * @return 汇总列定义
     */
    private static List<ExcelColumn<?>> reportSummaryColumns() {
        return List.of(
                ExcelColumn.<Object>builder("sheetName").header("Sheet名称").valueType(String.class).build(),
                ExcelColumn.<Object>builder("sheetIndex").header("Sheet索引").valueType(Integer.class).build(),
                ExcelColumn.<Object>builder("totalRows").header("总行数").valueType(Long.class).build(),
                ExcelColumn.<Object>builder("successRows").header("成功行数").valueType(Long.class).build(),
                ExcelColumn.<Object>builder("failedRows").header("失败行数").valueType(Long.class).build(),
                ExcelColumn.<Object>builder("errorCount").header("已收集错误数").valueType(Integer.class).build(),
                ExcelColumn.<Object>builder("errorTruncated").header("错误是否截断").valueType(Boolean.class).build());
    }

    /**
     * 报告“错误明细”表头列契约。
     *
     * @return 明细列定义
     */
    private static List<ExcelColumn<?>> reportDetailColumns() {
        return List.of(
                ExcelColumn.<Object>builder("sheetName").header("Sheet名称").valueType(String.class).build(),
                ExcelColumn.<Object>builder("sheetIndex").header("Sheet索引").valueType(Integer.class).build(),
                ExcelColumn.<Object>builder("rowNumber").header("Excel行号").valueType(Integer.class).build(),
                ExcelColumn.<Object>builder("columnId").header("列标识").valueType(String.class).build(),
                ExcelColumn.<Object>builder("columnIndex").header("列索引").valueType(Integer.class).build(),
                ExcelColumn.<Object>builder("errorCode").header("错误码").valueType(String.class).build(),
                ExcelColumn.<Object>builder("messageKey").header("消息Key").valueType(String.class).build(),
                ExcelColumn.<Object>builder("argCount").header("安全参数个数").valueType(Integer.class).build(),
                ExcelColumn.<Object>builder("args").header("安全参数").valueType(String.class).build(),
                ExcelColumn.<Object>builder("resultTruncated").header("结果已截断").valueType(Boolean.class).build());
    }

    /**
     * 按报告格式渲染行错误的安全参数，供断言比对。
     *
     * @param error 行错误
     * @return " | " 分隔的参数文本
     */
    private static String renderArgs(RowError error) {
        StringBuilder builder = new StringBuilder();
        for (Object arg : error.args()) {
            if (builder.length() > 0) {
                builder.append(" | ");
            }
            builder.append(arg == null ? "" : String.valueOf(arg));
        }
        return builder.toString();
    }

    // ------------------------------------------------------------------ (4) 新增限制

    /**
     * 单条目实际解压字节数与累计文本字符数上限：基于真实导出 xlsx 验证，超限在解析前失败且零回调。
     *
     * @throws IOException 测试工作簿写失败
     */
    @Test
    void rejectsSingleEntryAndCumulativeTextOverLimitBeforeParsing() throws IOException {
        byte[] real = exportBytes("数据", idColumns(),
                List.of(new Object[]{1001L}, new Object[]{1002L}));
        assertPreflightRejected(real,
                ExcelLimits.builder().maxSingleEntryUncompressedBytes(64).build(),
                ExcelErrorCode.ZIP_ENTRY_UNCOMPRESSED_SIZE_EXCEEDED);
        // 表头“编号”共 2 个字符，上限 1 必然超限（数值单元格不贡献文本）
        assertPreflightRejected(real,
                ExcelLimits.builder().maxCumulativeTextLength(1).build(),
                ExcelErrorCode.CUMULATIVE_TEXT_LENGTH_EXCEEDED);
    }

    /**
     * 共享字符串、样式与合并单元格数量上限：使用含对应 OOXML 结构的最小 ZIP，在 zip 预检阶段
     * 以明确错误码拒绝且不触发任何数据行回调。
     *
     * @throws IOException 测试工作簿写失败
     */
    @Test
    void rejectsSharedStringsStylesAndMergedCellsOverLimit() throws IOException {
        Map<String, byte[]> sharedStrings = baseEntries();
        sharedStrings.put("xl/sharedStrings.xml", ("<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<si><t>a</t></si><si><t>b</t></si><si><t>c</t></si></sst>").getBytes(StandardCharsets.UTF_8));
        assertPreflightRejected(XlsxTestSupport.zip(sharedStrings),
                ExcelLimits.builder().maxSharedStrings(2).build(),
                ExcelErrorCode.SHARED_STRINGS_LIMIT_EXCEEDED);

        Map<String, byte[]> styles = baseEntries();
        styles.put("xl/styles.xml", ("<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<cellXfs count=\"3\"><xf/><xf/><xf/></cellXfs></styleSheet>")
                .getBytes(StandardCharsets.UTF_8));
        assertPreflightRejected(XlsxTestSupport.zip(styles),
                ExcelLimits.builder().maxStyles(2).build(),
                ExcelErrorCode.STYLES_LIMIT_EXCEEDED);

        Map<String, byte[]> merged = baseEntries();
        merged.put("xl/worksheets/sheet1.xml", ("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<sheetData/><mergeCells count=\"3\"><mergeCell ref=\"A1:B1\"/><mergeCell ref=\"A2:B2\"/>"
                + "<mergeCell ref=\"A3:B3\"/></mergeCells></worksheet>")
                .getBytes(StandardCharsets.UTF_8));
        assertPreflightRejected(XlsxTestSupport.zip(merged),
                ExcelLimits.builder().maxMergedCells(2).build(),
                ExcelErrorCode.MERGED_CELLS_LIMIT_EXCEEDED);
    }

    /**
     * 新增限制项都可通过 ExcelLimits 配置，且超过绝对上限时构造期拒绝；默认值等于公开默认常量。
     */
    @Test
    void enforcesAbsoluteCeilingsForNewExcelLimits() {
        ExcelLimits defaults = ExcelLimits.defaults();
        assertThat(defaults.maxSingleEntryUncompressedBytes())
                .isEqualTo(ExcelLimits.DEFAULT_MAX_SINGLE_ENTRY_UNCOMPRESSED_BYTES);
        assertThat(defaults.maxSharedStrings()).isEqualTo(ExcelLimits.DEFAULT_MAX_SHARED_STRINGS);
        assertThat(defaults.maxStyles()).isEqualTo(ExcelLimits.DEFAULT_MAX_STYLES);
        assertThat(defaults.maxMergedCells()).isEqualTo(ExcelLimits.DEFAULT_MAX_MERGED_CELLS);
        assertThat(defaults.maxCumulativeTextLength()).isEqualTo(ExcelLimits.DEFAULT_MAX_CUMULATIVE_TEXT_LENGTH);

        assertThatThrownBy(() -> ExcelLimits.builder().maxSingleEntryUncompressedBytes(
                ExcelLimits.ABSOLUTE_MAX_SINGLE_ENTRY_UNCOMPRESSED_BYTES + 1).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ExcelLimits.builder()
                .maxSharedStrings(ExcelLimits.ABSOLUTE_MAX_SHARED_STRINGS + 1).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ExcelLimits.builder().maxStyles(ExcelLimits.ABSOLUTE_MAX_STYLES + 1).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ExcelLimits.builder().maxMergedCells(ExcelLimits.ABSOLUTE_MAX_MERGED_CELLS + 1)
                .build()).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ExcelLimits.builder().maxCumulativeTextLength(
                ExcelLimits.ABSOLUTE_MAX_CUMULATIVE_TEXT_LENGTH + 1).build())
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ExcelLimits.builder().maxStyles(0).build())
                .isInstanceOf(IllegalArgumentException.class);
    }

    /**
     * 以指定限制导入字节并断言预检抛出指定错误码、没有任何数据行被回调。
     *
     * @param xlsx 待导入字节
     * @param limits 资源上限
     * @param expected 期望错误码
     */
    private void assertPreflightRejected(byte[] xlsx, ExcelLimits limits, ExcelErrorCode expected) {
        List<ImportedRow> rows = new ArrayList<>();
        ExcelImportException error = catchThrowableOfType(
                () -> importer.importExcel(new ByteArrayInputStream(xlsx),
                        ImportOptions.builder(importIdColumns()).limits(limits).build(), rows::add),
                ExcelImportException.class);
        assertThat(error).isNotNull();
        assertThat(error.getErrorCode()).isEqualTo(expected);
        assertThat(rows).isEmpty();
    }

    /**
     * 构造仅含必需根条目的最小 OOXML 基础条目，供追加结构化 XML 做预检负向用例。
     *
     * @return 有序条目映射
     */
    private static Map<String, byte[]> baseEntries() {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("[Content_Types].xml", "<Types/>".getBytes(StandardCharsets.UTF_8));
        entries.put("xl/workbook.xml", "<workbook/>".getBytes(StandardCharsets.UTF_8));
        return entries;
    }
}
