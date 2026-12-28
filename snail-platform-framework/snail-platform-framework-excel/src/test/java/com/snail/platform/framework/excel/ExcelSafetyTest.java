package com.snail.platform.framework.excel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

/**
 * 安全与资源防护自动化测试：覆盖公式注入防护、非法文本、调用方流所有权、临时文件清理、
 * 输入输出大小/行/Sheet/列/文本上限、ZIP 预检（宏、路径穿越、外部实体、解压炸弹）以及取消与超时。
 *
 * <p>全部使用本地内存数据，不访问网络、数据库或真实业务系统。</p>
 */
class ExcelSafetyTest {

    /** 单列测试列声明：编号（字符串）。 */
    private static final List<ExcelColumn<?>> ID_COLUMNS = List.of(column("id", "编号", String.class));

    /** 被测导出入口。 */
    private final ExcelExporter exporter = new ExcelExporter();

    /** 被测导入入口。 */
    private final ExcelImporter importer = new ExcelImporter();

    /** 每个用例独立的临时目录，用于验证框架临时文件清理。 */
    @TempDir
    Path tempDir;

    /**
     * 构造单列声明。
     *
     * @param id 列标识
     * @param header 表头字面值
     * @param type 值类型
     * @return 列定义
     */
    private static ExcelColumn<Object> column(String id, String header, Class<?> type) {
        return ExcelColumn.<Object>builder(id).header(header).valueType(type).build();
    }

    /**
     * 基于内存行列表构造分页数据源，按请求页号与页大小切片。
     *
     * @param rows 全量测试行（仅存在于测试侧）
     * @param <T> 行类型
     * @return 分页数据源
     */
    private static <T> PagedDataSource<T> pages(List<T> rows) {
        return (pageIndex, pageSize) -> {
            int from = pageIndex * pageSize;
            if (from >= rows.size()) {
                return List.of();
            }
            return rows.subList(from, Math.min(rows.size(), from + pageSize));
        };
    }

    /**
     * 构造使用对象数组作为行值的导出 Sheet。
     *
     * @param name Sheet 名称
     * @param columns 列声明
     * @param rows 测试行
     * @return 导出 Sheet 定义
     */
    private static ExportSheet<Object[]> sheet(String name, List<ExcelColumn<?>> columns, List<Object[]> rows) {
        return ExportSheet.<Object[]>builder(name, columns, pages(rows), row -> row).build();
    }

    /**
     * 执行一次期望成功的导出并返回内存字节。
     *
     * @param options 导出配置
     * @return 导出的 xlsx 字节流
     */
    private ByteArrayOutputStream exportBytes(ExportOptions options) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        exporter.export(out, options);
        return out;
    }

    /**
     * 执行一次导入并收集成功行。
     *
     * @param xlsx xlsx 字节
     * @param options 导入配置
     * @return 成功回调的行
     */
    private List<ImportedRow> importRows(byte[] xlsx, ImportOptions options) {
        List<ImportedRow> rows = new ArrayList<>();
        importer.importExcel(new ByteArrayInputStream(xlsx), options, rows::add);
        return rows;
    }

    /**
     * 断言导出失败且未向目标写入任何半成品，返回框架异常供进一步断言错误码。
     *
     * @param options 导出配置
     * @return 框架导出异常
     */
    private ExcelExportException exportFailure(ExportOptions options) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ExcelExportException error =
                catchThrowableOfType(() -> exporter.export(out, options), ExcelExportException.class);
        assertThat(error).as("应抛出 ExcelExportException").isNotNull();
        assertThat(out.size()).as("失败导出不应向目标写入半成品").isZero();
        return error;
    }

    /**
     * 断言导入失败并返回框架异常。
     *
     * @param xlsx xlsx 字节
     * @param options 导入配置
     * @param sink 成功行收集器
     * @return 框架导入异常
     */
    private ExcelImportException importFailure(byte[] xlsx, ImportOptions options, List<ImportedRow> sink) {
        ExcelImportException error = catchThrowableOfType(
                () -> importer.importExcel(new ByteArrayInputStream(xlsx), options, sink::add),
                ExcelImportException.class);
        assertThat(error).as("应抛出 ExcelImportException").isNotNull();
        return error;
    }

    /**
     * 断言非法输入在预检/解析阶段被拒绝，且未回调任何业务行。
     *
     * @param bytes 待导入字节
     * @param limits 资源上限
     * @param expected 期望的框架错误码
     */
    private void assertRejected(byte[] bytes, ExcelLimits limits, ExcelErrorCode expected) {
        List<ImportedRow> sink = new ArrayList<>();
        ExcelImportException error = importFailure(bytes,
                ImportOptions.builder(ID_COLUMNS).limits(limits).build(), sink);
        assertThat(error.getErrorCode()).isEqualTo(expected);
        assertThat(sink).isEmpty();
    }

    /**
     * 列出目录中残留的条目，用于断言临时文件已清理。
     *
     * @param dir 目录
     * @return 当前条目
     * @throws IOException 列目录失败
     */
    private static List<Path> entries(Path dir) throws IOException {
        try (Stream<Path> paths = Files.list(dir)) {
            return paths.toList();
        }
    }

    /**
     * 构造模块所需的最小合法根条目，便于在其上叠加恶意条目。
     *
     * @return 有序条目映射
     */
    private static Map<String, byte[]> baseEntries() {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put("[Content_Types].xml", "<Types/>".getBytes(StandardCharsets.UTF_8));
        entries.put("xl/workbook.xml", "<workbook/>".getBytes(StandardCharsets.UTF_8));
        return entries;
    }

    /**
     * 构造一行手写单元格。
     *
     * @param cells 行内单元格
     * @return 不可变行
     */
    private static List<XlsxTestSupport.Cell> row(XlsxTestSupport.Cell... cells) {
        return List.of(cells);
    }

    /**
     * 生成单 Sheet 手写工作簿。
     *
     * @param sheetName Sheet 名称
     * @param rows 行集合
     * @return xlsx 字节
     * @throws IOException 写出失败
     */
    private static byte[] xlsx(String sheetName, List<List<XlsxTestSupport.Cell>> rows) throws IOException {
        return new XlsxTestSupport.Workbook().sheet(sheetName, rows).bytes();
    }

    /**
     * 验证字符串中以公式起始字符开头的值在默认策略下被安全文本化且可循环回读；
     * 同时验证负金额数值保持数值语义，REJECT 策略明确拒绝未经转义的字符串。
     */
    @Test
    void escapesFormulaLikeTextAndRejectsWhenConfigured() {
        List<ExcelColumn<?>> columns = List.of(
                column("text", "文本", String.class),
                column("amount", "金额", BigDecimal.class));
        String[] dangerous = {"=SUM(A1:A2)", "+1+1", "-2+3", "@cmd", "\tTAB", "\rCR", "\nLF"};
        List<Object[]> rows = new ArrayList<>();
        for (String value : dangerous) {
            rows.add(new Object[]{value, null});
        }
        rows.add(new Object[]{"normal", new BigDecimal("-12.50")});
        rows.add(new Object[]{"  spaced  ", new BigDecimal("0.10")});

        byte[] xlsx = exportBytes(ExportOptions.builder(sheet("保护", columns, rows)).build()).toByteArray();
        List<ImportedRow> imported = importRows(xlsx, ImportOptions.builder(columns).build());

        assertThat(imported).hasSize(rows.size());
        for (int i = 0; i < dangerous.length; i++) {
            assertThat(imported.get(i).get("text", String.class))
                    .as("危险文本应作为安全文本回读")
                    .isEqualTo("'" + dangerous[i]);
        }
        int normalIndex = dangerous.length;
        assertThat(imported.get(normalIndex).get("text", String.class)).isEqualTo("normal");
        assertThat(imported.get(normalIndex + 1).get("text", String.class)).isEqualTo("  spaced  ");
        assertThat(imported.get(normalIndex).get("amount", BigDecimal.class)).isEqualByComparingTo("-12.50");
        assertThat(imported.get(normalIndex + 1).get("amount", BigDecimal.class)).isEqualByComparingTo("0.10");

        List<Object[]> rejectedRows = List.<Object[]>of(new Object[]{"=1+1", null});
        ExportOptions rejectOptions = ExportOptions.builder(sheet("拒绝", columns, rejectedRows))
                .formulaInjectionPolicy(FormulaInjectionPolicy.REJECT)
                .build();
        ExcelExportException rejected = exportFailure(rejectOptions);
        assertThat(rejected.getErrorCode()).isEqualTo(ExcelErrorCode.FORMULA_INJECTION_REJECTED);
        assertThat(rejected.getArgs()).containsExactly("text");
    }

    /**
     * 验证导出拒绝 XML 非法控制字符、未配对代理项与超过文本上限的字符串，且不写目标流。
     */
    @Test
    void rejectsIllegalXmlCharactersAndOverlongTextOnExport() {
        List<ExcelColumn<?>> columns = List.of(column("text", "文本", String.class));

        ExcelExportException illegal = exportFailure(ExportOptions.builder(
                sheet("非法", columns, List.<Object[]>of(new Object[]{"bad\u0001char"}))).build());
        assertThat(illegal.getErrorCode()).isEqualTo(ExcelErrorCode.ILLEGAL_CHARACTER);
        assertThat(illegal.getArgs()).containsExactly("text");

        ExcelExportException surrogate = exportFailure(ExportOptions.builder(
                sheet("非法", columns, List.<Object[]>of(new Object[]{"broken\uD83D"}))).build());
        assertThat(surrogate.getErrorCode()).isEqualTo(ExcelErrorCode.ILLEGAL_CHARACTER);

        ExcelExportException tooLong = exportFailure(ExportOptions.builder(
                sheet("超长", columns, List.<Object[]>of(new Object[]{"01234567890"})))
                .limits(ExcelLimits.builder().maxTextLength(10).build()).build());
        assertThat(tooLong.getErrorCode()).isEqualTo(ExcelErrorCode.TEXT_TOO_LONG);
        assertThat(tooLong.getArgs()).containsExactly(10, 11);
    }

    /**
     * 验证成功导出/导入后不关闭调用方提供的流，且两个阶段都不在临时目录残留文件。
     *
     * @throws IOException 列目录失败
     */
    @Test
    void leavesCallerStreamsOpenAndCleansTempFiles() throws IOException {
        List<Object[]> rows = List.of(new Object[]{"a"}, new Object[]{"b"});
        ExportSheet<Object[]> dataSheet = ExportSheet.<Object[]>builder("数据", ID_COLUMNS, pages(rows), row -> row)
                .pageSize(2).build();
        TrackingOutputStream out = new TrackingOutputStream();
        ExportResult exportResult = exporter.export(out,
                ExportOptions.builder(dataSheet).tempDirectory(tempDir).build());
        assertThat(exportResult.sheetNames()).containsExactly("数据");
        assertThat(exportResult.totalRows()).isEqualTo(2L);
        assertThat(out.isClosed()).as("导出结束后不得关闭调用方输出流").isFalse();
        assertThat(out.size()).isPositive();
        assertThat(entries(tempDir)).as("导出临时文件应已清理").isEmpty();

        TrackingInputStream in = new TrackingInputStream(out.toByteArray());
        List<ImportedRow> imported = new ArrayList<>();
        ImportResult importResult = importer.importExcel(in,
                ImportOptions.builder(ID_COLUMNS).tempDirectory(tempDir).build(), imported::add);
        assertThat(importResult.successRows()).isEqualTo(2L);
        assertThat(imported).hasSize(2);
        assertThat(in.isClosed()).as("导入结束后不得关闭调用方输入流").isFalse();
        assertThat(entries(tempDir)).as("导入临时文件应已清理").isEmpty();
    }

    /**
     * 验证数据源异常、目标流写入异常与输出超限均转换为稳定错误码，
     * 不向消息泄露底层异常文本，并在失败后清理临时目录。
     *
     * @throws IOException 列目录失败
     */
    @Test
    void reportsExportFailuresWithoutLeakingCauseMessagesAndCleansTempFiles() throws IOException {
        PagedDataSource<Object[]> failing = (pageIndex, pageSize) -> {
            throw new IllegalStateException("secret-db-dsn");
        };
        ExportSheet<Object[]> failingSheet = ExportSheet.<Object[]>builder("失败", ID_COLUMNS, failing, row -> row).build();
        ExcelExportException dataSourceError = exportFailure(
                ExportOptions.builder(failingSheet).tempDirectory(tempDir).build());
        assertThat(dataSourceError.getErrorCode()).isEqualTo(ExcelErrorCode.DATA_SOURCE_ERROR);
        assertThat(dataSourceError.getMessage()).doesNotContain("secret-db-dsn");
        assertThat(entries(tempDir)).as("数据源失败后临时文件应已清理").isEmpty();

        List<Object[]> rows = List.of(new Object[]{"a"}, new Object[]{"b"});
        ExcelExportException outputTooLarge = exportFailure(ExportOptions.builder(sheet("数据", ID_COLUMNS, rows))
                .tempDirectory(tempDir)
                .limits(ExcelLimits.builder().maxOutputBytes(32).build()).build());
        assertThat(outputTooLarge.getErrorCode()).isEqualTo(ExcelErrorCode.OUTPUT_TOO_LARGE);
        assertThat(entries(tempDir)).as("输出超限后临时文件应已清理").isEmpty();
        assertThat(outputTooLarge.getMessage()).doesNotContain(tempDir.toString());

        OutputStream failingTarget = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw new IOException("disk-full-secret");
            }

            @Override
            public void write(byte[] b, int off, int len) throws IOException {
                throw new IOException("disk-full-secret");
            }
        };
        ExcelExportException ioError = catchThrowableOfType(
                () -> exporter.export(failingTarget,
                        ExportOptions.builder(sheet("数据", ID_COLUMNS, rows)).tempDirectory(tempDir).build()),
                ExcelExportException.class);
        assertThat(ioError).isNotNull();
        assertThat(ioError.getErrorCode()).isEqualTo(ExcelErrorCode.IO_ERROR);
        assertThat(ioError.getMessage()).doesNotContain("disk-full-secret");
        assertThat(entries(tempDir)).as("目标流写入失败后临时文件应已清理").isEmpty();
    }

    /**
     * 验证输入大小、行数、Sheet 数、列数与文本长度上限在导入/导出两端的实际生效位置。
     *
     * @throws IOException 构造手写工作簿失败
     */
    @Test
    void enforcesInputRowSheetColumnAndTextLimits() throws IOException {
        List<Object[]> rows = List.of(new Object[]{"a"}, new Object[]{"b"});
        byte[] xlsx = exportBytes(ExportOptions.builder(sheet("数据", ID_COLUMNS, rows)).build()).toByteArray();
        assertThat(xlsx.length).isGreaterThan(64);

        List<ImportedRow> sink = new ArrayList<>();
        ExcelImportException inputTooLarge = importFailure(xlsx,
                ImportOptions.builder(ID_COLUMNS).limits(ExcelLimits.builder().maxInputBytes(64).build()).build(),
                sink);
        assertThat(inputTooLarge.getErrorCode()).isEqualTo(ExcelErrorCode.INPUT_TOO_LARGE);
        assertThat(sink).isEmpty();

        ExcelImportException rowLimit = importFailure(xlsx,
                ImportOptions.builder(ID_COLUMNS).limits(ExcelLimits.builder().maxRows(1).build()).build(),
                new ArrayList<>());
        assertThat(rowLimit.getErrorCode()).isEqualTo(ExcelErrorCode.ROW_LIMIT_EXCEEDED);

        ExcelExportException exportRowLimit = exportFailure(ExportOptions.builder(sheet("数据", ID_COLUMNS, rows))
                .limits(ExcelLimits.builder().maxRows(1).build()).build());
        assertThat(exportRowLimit.getErrorCode()).isEqualTo(ExcelErrorCode.ROW_LIMIT_EXCEEDED);

        byte[] twoSheets = new XlsxTestSupport.Workbook()
                .sheet("A", List.of(row(XlsxTestSupport.text("编号")), row(XlsxTestSupport.text("a"))))
                .sheet("B", List.of(row(XlsxTestSupport.text("编号")), row(XlsxTestSupport.text("b"))))
                .bytes();
        ExcelImportException sheetLimit = importFailure(twoSheets,
                ImportOptions.builder(ID_COLUMNS).limits(ExcelLimits.builder().maxSheets(1).build()).build(),
                new ArrayList<>());
        assertThat(sheetLimit.getErrorCode()).isEqualTo(ExcelErrorCode.SHEET_LIMIT_EXCEEDED);

        ExportSheet<Object[]> oneSheet = sheet("数据", ID_COLUMNS, rows);
        IllegalArgumentException sheetsRejected = catchThrowableOfType(
                () -> ExportOptions.builder(oneSheet, oneSheet)
                        .limits(ExcelLimits.builder().maxSheets(1).build()).build(),
                IllegalArgumentException.class);
        assertThat(sheetsRejected).isNotNull();

        List<ExcelColumn<?>> twoColumns = List.of(
                column("a", "A", String.class),
                column("b", "B", String.class));
        ExportSheet<Object[]> wideSheet = sheet("数据", twoColumns, List.<Object[]>of(new Object[]{"a", "b"}));
        IllegalArgumentException columnsRejected = catchThrowableOfType(
                () -> ExportOptions.builder(wideSheet)
                        .limits(ExcelLimits.builder().maxColumns(1).build()).build(),
                IllegalArgumentException.class);
        assertThat(columnsRejected).isNotNull();

        ImportResult textLimited = importResult(
                xlsx("数据", List.of(
                        row(XlsxTestSupport.text("编号")),
                        row(XlsxTestSupport.text("long-a")),
                        row(XlsxTestSupport.text("long-b")))),
                ImportOptions.builder(ID_COLUMNS).limits(ExcelLimits.builder().maxTextLength(3).build()).build());
        assertThat(textLimited.successRows()).isZero();
        assertThat(textLimited.failedRows()).isEqualTo(2L);
        assertThat(textLimited.errors()).hasSize(2).allSatisfy(error -> {
            assertThat(error.errorCode()).isEqualTo(ExcelRowErrorCode.TEXT_TOO_LONG.code());
            assertThat(error.args()).containsExactly(3, 6);
        });

        byte[] wideData = xlsx("数据", List.of(
                row(XlsxTestSupport.text("编号")),
                row(XlsxTestSupport.text("a"), XlsxTestSupport.text("b"))));
        ExcelImportException columnLimit = importFailure(wideData,
                ImportOptions.builder(ID_COLUMNS).limits(ExcelLimits.builder().maxColumns(1).build()).build(),
                new ArrayList<>());
        assertThat(columnLimit.getErrorCode()).isEqualTo(ExcelErrorCode.COLUMN_LIMIT_EXCEEDED);
    }

    /**
     * 验证非 ZIP、空文件与 OLE2 伪装文件在进入引擎前被拒绝。
     */
    @Test
    void rejectsCorruptEmptyAndOle2DisguisedFiles() {
        ExcelLimits defaults = ExcelLimits.builder().build();
        assertRejected(new byte[0], defaults, ExcelErrorCode.INVALID_FILE);
        assertRejected("not-a-zip-file".getBytes(StandardCharsets.UTF_8), defaults, ExcelErrorCode.INVALID_FILE);
        assertRejected(new byte[]{0x50, 0x4B, 0x03, 0x04, 0x00, 0x00, 0x00}, defaults, ExcelErrorCode.INVALID_FILE);

        byte[] ole2 = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0,
                (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1, 0, 0, 0, 0};
        assertRejected(ole2, defaults, ExcelErrorCode.UNSUPPORTED_FORMAT);
    }

    /**
     * 验证 ZIP 预检在解析前拒绝宏、路径穿越、非白名单根路径、绝对路径、大小写重名、外部实体、
     * 超条目数、超解压总量与超压缩比，且不回调任何业务行。
     *
     * @throws IOException 构造 ZIP 失败
     */
    @Test
    void rejectsUnsafeZipStructuresAndDecompressionBombsBeforeParsing() throws IOException {
        ExcelLimits defaults = ExcelLimits.builder().build();

        Map<String, byte[]> macro = baseEntries();
        macro.put("xl/vbaProject.bin", new byte[]{1, 2, 3});
        assertRejected(XlsxTestSupport.zip(macro), defaults, ExcelErrorCode.MACRO_NOT_ALLOWED);

        Map<String, byte[]> doctype = baseEntries();
        doctype.put("xl/workbook.xml",
                "<!DOCTYPE workbook [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]><workbook/>"
                        .getBytes(StandardCharsets.UTF_8));
        assertRejected(XlsxTestSupport.zip(doctype), defaults, ExcelErrorCode.UNSAFE_XML);

        Map<String, byte[]> entity = baseEntries();
        entity.put("xl/workbook.xml", "<!ENTITY xxe SYSTEM \"file:///etc/passwd\"><workbook/>"
                .getBytes(StandardCharsets.UTF_8));
        assertRejected(XlsxTestSupport.zip(entity), defaults, ExcelErrorCode.UNSAFE_XML);

        Map<String, byte[]> traversal = baseEntries();
        traversal.put("../evil.txt", "x".getBytes(StandardCharsets.UTF_8));
        assertRejected(XlsxTestSupport.zip(traversal), defaults, ExcelErrorCode.ZIP_UNSAFE_ENTRY);

        Map<String, byte[]> absolute = baseEntries();
        absolute.put("/evil.txt", "x".getBytes(StandardCharsets.UTF_8));
        assertRejected(XlsxTestSupport.zip(absolute), defaults, ExcelErrorCode.ZIP_UNSAFE_ENTRY);

        Map<String, byte[]> unknownRoot = baseEntries();
        unknownRoot.put("evil.txt", "x".getBytes(StandardCharsets.UTF_8));
        assertRejected(XlsxTestSupport.zip(unknownRoot), defaults, ExcelErrorCode.ZIP_UNSAFE_ENTRY);

        Map<String, byte[]> duplicate = baseEntries();
        duplicate.put("XL/workbook.xml", "<workbook/>".getBytes(StandardCharsets.UTF_8));
        assertRejected(XlsxTestSupport.zip(duplicate), defaults, ExcelErrorCode.ZIP_UNSAFE_ENTRY);

        byte[] base = XlsxTestSupport.zip(baseEntries());
        assertRejected(base, ExcelLimits.builder().maxZipEntries(1).build(),
                ExcelErrorCode.ZIP_ENTRY_COUNT_EXCEEDED);
        assertRejected(base, ExcelLimits.builder().maxUncompressedBytes(16).build(),
                ExcelErrorCode.ZIP_UNCOMPRESSED_SIZE_EXCEEDED);

        Map<String, byte[]> big = baseEntries();
        big.put("xl/media/big.bin", "A".repeat(200_000).getBytes(StandardCharsets.UTF_8));
        assertRejected(XlsxTestSupport.zip(big), ExcelLimits.builder().maxCompressionRatio(10).build(),
                ExcelErrorCode.ZIP_COMPRESSION_RATIO_EXCEEDED);
    }

    /**
     * 验证 UTF-16LE/BE（含/不含 BOM）、大写 XML 扩展名与多点路径均不能绕过预检，
     * 且 UTF-16 压缩炸弹与普通条目一样按实际解压字节计入压缩比限制。
     *
     * @throws IOException 构造 ZIP 失败
     */
    @Test
    void rejectsUnicodeEncodedXmlDtdAndMeasuresUtf16ZipBombByActualBytes() throws IOException {
        ExcelLimits defaults = ExcelLimits.builder().build();
        for (Charset charset : List.of(StandardCharsets.UTF_16LE, StandardCharsets.UTF_16BE)) {
            for (boolean bom : new boolean[]{false, true}) {
                String encoding = charset.name();
                String xml = "<?xml version=\"1.0\" encoding=\"" + encoding
                        + "\"?><!DOCTYPE workbook [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]><workbook/>";
                Map<String, byte[]> entries = baseEntries();
                entries.put("xl/workbook.xml", XlsxTestSupport.encodeXml(xml, charset, bom));
                assertRejected(XlsxTestSupport.zip(entries), defaults, ExcelErrorCode.UNSAFE_XML);
            }
        }

        Map<String, byte[]> undeclared = baseEntries();
        undeclared.put("xl/workbook.xml",
                XlsxTestSupport.encodeXml("<!DOCTYPE workbook><workbook/>", StandardCharsets.UTF_16LE, false));
        assertRejected(XlsxTestSupport.zip(undeclared), defaults, ExcelErrorCode.UNSAFE_XML);

        Map<String, byte[]> styles = baseEntries();
        styles.put("xl/styles.xml", XlsxTestSupport.encodeXml(
                "<?xml version=\"1.0\" encoding=\"UTF-16BE\"?><!DOCTYPE styleSheet><styleSheet/>",
                StandardCharsets.UTF_16BE, true));
        assertRejected(XlsxTestSupport.zip(styles), defaults, ExcelErrorCode.UNSAFE_XML);

        // 大写扩展名条目仍须按 XML 扫描，不能因大小写判断遗漏
        Map<String, byte[]> uppercase = baseEntries();
        uppercase.remove("xl/workbook.xml");
        uppercase.put("xl/WORKBOOK.XML", "<!DOCTYPE workbook><workbook/>".getBytes(StandardCharsets.UTF_8));
        assertRejected(XlsxTestSupport.zip(uppercase), defaults, ExcelErrorCode.UNSAFE_XML);

        Map<String, byte[]> dotSegment = baseEntries();
        dotSegment.put("xl/./evil.xml", "<x/>".getBytes(StandardCharsets.UTF_8));
        assertRejected(XlsxTestSupport.zip(dotSegment), defaults, ExcelErrorCode.ZIP_UNSAFE_ENTRY);

        // UTF-16 编码的大内容同样逐字节计入压缩比，不能借编码差异绕过解压炸弹限制
        String bigXml = "<?xml version=\"1.0\" encoding=\"UTF-16LE\"?><workbook>"
                + " ".repeat(20_000) + "</workbook>";
        Map<String, byte[]> utf16Bomb = baseEntries();
        utf16Bomb.put("xl/workbook.xml",
                XlsxTestSupport.encodeXml(bigXml, StandardCharsets.UTF_16LE, true));
        assertRejected(XlsxTestSupport.zip(utf16Bomb), ExcelLimits.builder().maxCompressionRatio(5).build(),
                ExcelErrorCode.ZIP_COMPRESSION_RATIO_EXCEEDED);
    }

    /**
     * 验证导出前、导出过程中及导入前观察到取消标记时返回稳定 CANCELLED 错误码并清理临时文件。
     *
     * @throws IOException 列目录失败
     */
    @Test
    void honoursCancellationBeforeAndDuringExportAndBeforeImport() throws IOException {
        List<Object[]> rows = List.of(new Object[]{"a"}, new Object[]{"b"});
        ExcelExportException immediate = exportFailure(ExportOptions.builder(sheet("数据", ID_COLUMNS, rows))
                .cancellationToken(() -> true).build());
        assertThat(immediate.getErrorCode()).isEqualTo(ExcelErrorCode.CANCELLED);

        AtomicInteger checks = new AtomicInteger();
        CancellationToken cancelAfterThreeChecks = () -> checks.incrementAndGet() >= 3;
        ExcelExportException during = exportFailure(ExportOptions.builder(sheet("数据", ID_COLUMNS, rows))
                .cancellationToken(cancelAfterThreeChecks).tempDirectory(tempDir).build());
        assertThat(during.getErrorCode()).isEqualTo(ExcelErrorCode.CANCELLED);
        assertThat(checks.get()).isGreaterThanOrEqualTo(3);
        assertThat(entries(tempDir)).as("取消后临时文件应已清理").isEmpty();

        byte[] xlsx = exportBytes(ExportOptions.builder(sheet("数据", ID_COLUMNS, rows)).build()).toByteArray();
        ExcelImportException importCancelled = importFailure(xlsx, ImportOptions.builder(ID_COLUMNS)
                .cancellationToken(() -> true).tempDirectory(tempDir).build(), new ArrayList<>());
        assertThat(importCancelled.getErrorCode()).isEqualTo(ExcelErrorCode.CANCELLED);
        assertThat(entries(tempDir)).as("导入取消后临时文件应已清理").isEmpty();
    }

    /**
     * 验证导出数据源阻塞超时与导入输入流阻塞超时均返回 TIMEOUT，且不关闭调用方输入流、临时文件被清理。
     *
     * @throws IOException 列目录失败
     */
    @Test
    void interruptsTimedOutExportAndImport() throws IOException {
        PagedDataSource<Object[]> slowSource = (pageIndex, pageSize) -> {
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
            return List.<Object[]>of(new Object[]{"a"});
        };
        ExportSheet<Object[]> slowSheet = ExportSheet.<Object[]>builder("慢", ID_COLUMNS, slowSource, row -> row).build();
        ExcelExportException exportTimeout = exportFailure(ExportOptions.builder(slowSheet)
                .limits(ExcelLimits.builder().timeout(Duration.ofMillis(30)).build())
                .tempDirectory(tempDir).build());
        assertThat(exportTimeout.getErrorCode()).isEqualTo(ExcelErrorCode.TIMEOUT);
        assertThat(entries(tempDir)).as("导出超时后临时文件应已清理").isEmpty();

        byte[] xlsx = exportBytes(ExportOptions.builder(
                sheet("数据", ID_COLUMNS, List.<Object[]>of(new Object[]{"a"}))).build()).toByteArray();
        SlowInputStream slowInput = new SlowInputStream(xlsx, 100);
        ExcelImportException importTimeout = catchThrowableOfType(
                () -> importer.importExcel(slowInput, ImportOptions.builder(ID_COLUMNS)
                        .limits(ExcelLimits.builder().timeout(Duration.ofMillis(30)).build())
                        .tempDirectory(tempDir).build(), row -> { }),
                ExcelImportException.class);
        assertThat(importTimeout).isNotNull();
        assertThat(importTimeout.getErrorCode()).isEqualTo(ExcelErrorCode.TIMEOUT);
        assertThat(slowInput.isClosed()).as("导入超时不得关闭调用方输入流").isFalse();
        assertThat(entries(tempDir)).as("导入超时后临时文件应已清理").isEmpty();
    }

    /**
     * 执行一次期望成功的导入并返回统计结果。
     *
     * @param xlsx xlsx 字节
     * @param options 导入配置
     * @return 导入统计
     */
    private ImportResult importResult(byte[] xlsx, ImportOptions options) {
        return importer.importExcel(new ByteArrayInputStream(xlsx), options, row -> { });
    }

    /**
     * 记录是否被关闭的输入流，用于验证框架不关闭调用方流。
     */
    private static final class TrackingInputStream extends ByteArrayInputStream {

        /** 是否收到过 close 调用。 */
        private boolean closed;

        /**
         * @param data 内存字节
         */
        TrackingInputStream(byte[] data) {
            super(data);
        }

        /** 只记录关闭动作，不调用父类 close，以保留观察能力。 */
        @Override
        public void close() {
            closed = true;
        }

        /**
         * @return 是否被关闭
         */
        boolean isClosed() {
            return closed;
        }
    }

    /**
     * 记录是否被关闭的内存输出流，用于验证框架不关闭调用方流。
     */
    private static final class TrackingOutputStream extends ByteArrayOutputStream {

        /** 是否收到过 close 调用。 */
        private boolean closed;

        /** 只记录关闭动作，不调用父类 close。 */
        @Override
        public void close() {
            closed = true;
        }

        /**
         * @return 是否被关闭
         */
        boolean isClosed() {
            return closed;
        }
    }

    /**
     * 首次读取时阻塞指定毫秒的输入流，用于验证导入超时检查不依赖解析器主动配合。
     */
    private static final class SlowInputStream extends ByteArrayInputStream {

        /** 首次读取的阻塞毫秒数。 */
        private final long delayMillis;

        /** 是否已经阻塞过一次。 */
        private boolean delayed;

        /** 是否收到过 close 调用。 */
        private boolean closed;

        /**
         * @param data 内存字节
         * @param delayMillis 首次读取阻塞毫秒数
         */
        SlowInputStream(byte[] data, long delayMillis) {
            super(data);
            this.delayMillis = delayMillis;
        }

        /**
         * 首次批量读取先睡眠再返回真实数据，模拟慢输入。
         *
         * @param b 目标缓冲
         * @param off 偏移
         * @param len 最大长度
         * @return 实际读取字节数
         */
        @Override
        public synchronized int read(byte[] b, int off, int len) {
            if (!delayed) {
                delayed = true;
                try {
                    Thread.sleep(delayMillis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            return super.read(b, off, len);
        }

        /** 只记录关闭动作，用于验证超时失败时也不关闭调用方输入流。 */
        @Override
        public void close() {
            closed = true;
        }

        /**
         * @return 是否被关闭
         */
        boolean isClosed() {
            return closed;
        }
    }
}
