package com.snail.platform.framework.excel;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.snail.platform.framework.excel.convert.CellConversionException;
import com.snail.platform.framework.excel.convert.CellConverter;
import com.snail.platform.framework.excel.convert.ReadCellContext;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * 导出→回读的端到端测试：验证多工作表、列顺序、类型、金额精度、日期时间、枚举、空值与分页数据源。
 */
class ExcelRoundTripTest {

    /** 测试用状态枚举，验证显式映射而非枚举名隐式约定。 */
    enum Status {
        /** 启用。 */
        ACTIVE,
        /** 停用。 */
        INACTIVE
    }

    /** 明细行 DTO。 */
    record DetailRow(long id, String title, BigDecimal amount, LocalDateTime occurredAt, Status status, String remark) {
    }

    /** 汇总行 DTO。 */
    record SummaryRow(String period, BigDecimal total, Instant instant, LocalDate day) {
    }

    /** 导出器：每次测试独立实例，验证无隐藏静态状态依赖。 */
    private final ExcelExporter exporter = new ExcelExporter();

    /** 导入器：每次测试独立实例。 */
    private final ExcelImporter importer = new ExcelImporter();

    /** 明细业务数据：含超 double 精度金额、前后空格、负金额与空备注。 */
    private static List<DetailRow> detailRows() {
        List<DetailRow> rows = new ArrayList<>();
        rows.add(new DetailRow(1L, "  保留空格  ", new BigDecimal("12345678901234567890.1234"),
                LocalDateTime.of(2024, 3, 5, 23, 30, 15), Status.ACTIVE, null));
        rows.add(new DetailRow(2L, "普通标题", new BigDecimal("19.99"),
                LocalDateTime.of(2024, 1, 2, 0, 0), Status.INACTIVE, "备注"));
        rows.add(new DetailRow(3L, "第三行", new BigDecimal("-12.50"),
                LocalDateTime.of(2025, 12, 31, 23, 59, 59), Status.ACTIVE, ""));
        return rows;
    }

    /** 汇总业务数据：含带纳秒的瞬时时间与闰日日期。 */
    private static List<SummaryRow> summaryRows() {
        return List.of(
                new SummaryRow("2024-01", new BigDecimal("100.50"), Instant.parse("2024-03-05T15:30:15Z"), LocalDate.of(2024, 2, 29)),
                new SummaryRow("2024-02", BigDecimal.ZERO, Instant.parse("2024-01-01T00:00:00.123456789Z"), LocalDate.of(2024, 12, 31)));
    }

    /** 导出明细工作表，列顺序按声明定义。 */
    private static ExportSheet<DetailRow> detailSheet(List<DetailRow> rows) {
        EnumMapping<Status> statusMapping = EnumMapping.builder(Status.class)
                .option(Status.ACTIVE, "启用").option(Status.INACTIVE, "停用").build();
        List<ExcelColumn<?>> columns = List.of(
                ExcelColumn.<DetailRow>builder("id").header("单据编号").required().valueType(Long.class).valueExtractor(DetailRow::id).build(),
                ExcelColumn.<DetailRow>builder("title").header("标题").valueType(String.class).valueExtractor(DetailRow::title).build(),
                ExcelColumn.<DetailRow>builder("amount").header("金额").valueType(BigDecimal.class).valueExtractor(DetailRow::amount).width(24).build(),
                ExcelColumn.<DetailRow>builder("occurredAt").header("发生时间").valueType(LocalDateTime.class).valueExtractor(DetailRow::occurredAt).build(),
                ExcelColumn.<DetailRow>builder("status").header("状态").enumMapping(statusMapping).valueExtractor(DetailRow::status).build(),
                ExcelColumn.<DetailRow>builder("remark").header("备注").valueType(String.class).valueExtractor(DetailRow::remark).build());
        return ExportSheet.builder("明细", columns, (pageIndex, pageSize) -> pageIndex == 0 ? rows : List.of()).pageSize(50).build();
    }

    /** 导出汇总工作表：独立列定义，验证多 Sheet 各自列结构互不串扰。 */
    private static ExportSheet<SummaryRow> summarySheet(List<SummaryRow> rows) {
        List<ExcelColumn<?>> columns = List.of(
                ExcelColumn.<SummaryRow>builder("period").header("期间").valueType(String.class).valueExtractor(SummaryRow::period).build(),
                ExcelColumn.<SummaryRow>builder("total").header("合计").valueType(BigDecimal.class).valueExtractor(SummaryRow::total).build(),
                ExcelColumn.<SummaryRow>builder("instant").header("记账时刻").valueType(Instant.class).valueExtractor(SummaryRow::instant).build(),
                ExcelColumn.<SummaryRow>builder("day").header("业务日期").valueType(LocalDate.class).valueExtractor(SummaryRow::day).build());
        return ExportSheet.builder("汇总", columns, (pageIndex, pageSize) -> pageIndex == 0 ? rows : List.of()).build();
    }

    /** 导出两个工作表并回读，验证值、精度、日期、枚举、空值与统计一致。 */
    @Test
    void exportsAndReimportsMultipleSheetsWithExactValues() throws Exception {
        List<ExportSheet<?>> sheets = List.of(detailSheet(detailRows()), summarySheet(summaryRows()));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ExportOptions exportOptions = ExportOptions.builder(sheets).zoneId(ZoneId.of("UTC")).build();
        ExportResult exportResult = exporter.export(out, exportOptions);
        assertThat(exportResult.sheetNames()).containsExactly("明细", "汇总");
        assertThat(exportResult.totalRows()).isEqualTo(5L);
        byte[] xlsx = out.toByteArray();
        assertThat(xlsx).isNotEmpty();
        assertThat(xlsx[0]).isEqualTo((byte) 'P');
        assertThat(xlsx[1]).isEqualTo((byte) 'K');

        // 回读时按不同顺序声明列，映射依据表头文本而非列序号
        EnumMapping<Status> statusMapping = EnumMapping.builder(Status.class)
                .option(Status.ACTIVE, "启用").option(Status.INACTIVE, "停用").build();
        List<ExcelColumn<?>> readColumns = List.of(
                ExcelColumn.<DetailRow>builder("amount").header("金额").valueType(BigDecimal.class).build(),
                ExcelColumn.<DetailRow>builder("id").header("单据编号").required().valueType(Long.class).build(),
                ExcelColumn.<DetailRow>builder("occurredAt").header("发生时间").valueType(LocalDateTime.class).build(),
                ExcelColumn.<DetailRow>builder("title").header("标题").valueType(String.class).build(),
                ExcelColumn.<DetailRow>builder("status").header("状态").enumMapping(statusMapping).build(),
                ExcelColumn.<DetailRow>builder("remark").header("备注").valueType(String.class).build());
        List<ImportedRow> detailRead = new ArrayList<>();
        ImportResult detailResult = importer.importExcel(new ByteArrayInputStream(xlsx),
                ImportOptions.builder(readColumns).sheetName("明细").zoneId(ZoneId.of("Asia/Shanghai")).build(), detailRead::add);
        assertThat(detailResult.sheetName()).isEqualTo("明细");
        assertThat(detailResult.sheetIndex()).isZero();
        assertThat(detailResult.totalRows()).isEqualTo(3L);
        assertThat(detailResult.successRows()).isEqualTo(3L);
        assertThat(detailResult.failedRows()).isZero();
        assertThat(detailResult.errorCount()).isZero();
        assertThat(detailResult.truncated()).isFalse();
        assertThat(detailResult.errors()).isEmpty();
        assertThat(detailRead).hasSize(3);

        ImportedRow first = detailRead.get(0);
        assertThat(first.sheetName()).isEqualTo("明细");
        assertThat(first.sheetIndex()).isZero();
        assertThat(first.rowNumber()).isEqualTo(2);
        assertThat(first.columnIds()).containsExactly("amount", "id", "occurredAt", "title", "status", "remark");
        assertThat(first.get("id", Long.class)).isEqualTo(1L);
        assertThat(first.get("title", String.class)).isEqualTo("  保留空格  ");
        assertThat(first.get("amount", BigDecimal.class)).isEqualTo(new BigDecimal("12345678901234567890.1234"));
        assertThat(first.get("occurredAt", LocalDateTime.class)).isEqualTo(LocalDateTime.of(2024, 3, 5, 23, 30, 15));
        assertThat(first.get("status", Status.class)).isEqualTo(Status.ACTIVE);
        assertThat(first.get("remark")).isNull();
        // 按序号读取与按列 id 读取一致，未声明顺序索引不代表 Excel 列位置
        assertThat(first.get(1)).isEqualTo(1L);

        ImportedRow second = detailRead.get(1);
        assertThat(second.get("id", Long.class)).isEqualTo(2L);
        assertThat(second.get("amount", BigDecimal.class)).isEqualByComparingTo("19.99");
        assertThat(second.get("status", Status.class)).isEqualTo(Status.INACTIVE);
        assertThat(second.get("remark", String.class)).isEqualTo("备注");

        ImportedRow third = detailRead.get(2);
        assertThat(third.get("amount", BigDecimal.class)).isEqualByComparingTo("-12.50");
        // 引擎把空字符串按空白单元格写出，回读为 null；null 与空串都表示无文本值
        assertThat(third.get("remark")).isNull();
        assertThat(third.get("status", Status.class)).isEqualTo(Status.ACTIVE);

        // 汇总表使用第二个工作表索引读取，并验证带偏移的瞬时时间与本地日期
        List<ExcelColumn<?>> summaryColumns = List.of(
                ExcelColumn.<SummaryRow>builder("instant").header("记账时刻").valueType(Instant.class).build(),
                ExcelColumn.<SummaryRow>builder("period").header("期间").valueType(String.class).build(),
                ExcelColumn.<SummaryRow>builder("day").header("业务日期").valueType(LocalDate.class).build(),
                ExcelColumn.<SummaryRow>builder("total").header("合计").valueType(BigDecimal.class).build());
        List<ImportedRow> summaryRead = new ArrayList<>();
        ImportResult summaryResult = importer.importExcel(new ByteArrayInputStream(xlsx),
                ImportOptions.builder(summaryColumns).sheetIndex(1).zoneId(ZoneId.of("America/New_York")).build(), summaryRead::add);
        assertThat(summaryResult.sheetName()).isEqualTo("汇总");
        assertThat(summaryResult.sheetIndex()).isEqualTo(1);
        assertThat(summaryResult.successRows()).isEqualTo(2L);
        assertThat(summaryRead).hasSize(2);
        assertThat(summaryRead.get(0).rowNumber()).isEqualTo(2);
        assertThat(summaryRead.get(0).get("instant", Instant.class)).isEqualTo(Instant.parse("2024-03-05T15:30:15Z"));
        assertThat(summaryRead.get(0).get("day", LocalDate.class)).isEqualTo(LocalDate.of(2024, 2, 29));
        assertThat(summaryRead.get(0).get("total", BigDecimal.class)).isEqualByComparingTo("100.50");
        assertThat(summaryRead.get(1).get("instant", Instant.class)).isEqualTo(Instant.parse("2024-01-01T00:00:00.123456789Z"));
        assertThat(summaryRead.get(1).get("period", String.class)).isEqualTo("2024-02");
        assertThat(summaryRead.get(1).get("total", BigDecimal.class)).isEqualByComparingTo(BigDecimal.ZERO);
    }

    /** 表头字面值与 i18n key、枚举显示名 key 经同一文本解析器导出并回读。 */
    @Test
    void resolvesI18nHeaderKeysAndEnumOptionKeysOnExportAndImport() {
        Map<String, String> dictionary = Map.of(
                "excel.col.no", "编号",
                "excel.col.status", "状态",
                "excel.col.title", "标题",
                "excel.status.on", "启用",
                "excel.status.off", "停用");
        ExcelTextResolver resolver = key -> dictionary.getOrDefault(key, key);
        EnumMapping<Status> keyMapping = EnumMapping.builder(Status.class)
                .optionKey(Status.ACTIVE, "excel.status.on").optionKey(Status.INACTIVE, "excel.status.off").build();
        List<ExcelColumn<?>> writeColumns = List.of(
                ExcelColumn.<DetailRow>builder("id").headerKey("excel.col.no").valueType(Long.class).valueExtractor(DetailRow::id).build(),
                ExcelColumn.<DetailRow>builder("status").headerKey("excel.col.status").enumMapping(keyMapping).valueExtractor(DetailRow::status).build(),
                ExcelColumn.<DetailRow>builder("title").headerKey("excel.col.title").valueType(String.class).valueExtractor(DetailRow::title).build());
        List<DetailRow> rows = List.of(new DetailRow(7L, "本地化", BigDecimal.ONE, LocalDateTime.of(2024, 1, 1, 0, 0), Status.INACTIVE, null));
        ExportSheet<DetailRow> sheet = ExportSheet.builder("本地化", writeColumns, (pageIndex, pageSize) -> pageIndex == 0 ? rows : List.of()).build();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        exporter.export(out, ExportOptions.builder(sheet).textResolver(resolver).build());
        byte[] xlsx = out.toByteArray();

        // 用解析器定义的 key 列导入成功，说明表头与枚举均写出为解析后的文本
        List<ExcelColumn<?>> readColumns = List.of(
                ExcelColumn.<DetailRow>builder("id").headerKey("excel.col.no").valueType(Long.class).build(),
                ExcelColumn.<DetailRow>builder("status").headerKey("excel.col.status").enumMapping(keyMapping).build(),
                ExcelColumn.<DetailRow>builder("title").headerKey("excel.col.title").valueType(String.class).build());
        List<ImportedRow> read = new ArrayList<>();
        ImportResult result = importer.importExcel(new ByteArrayInputStream(xlsx),
                ImportOptions.builder(readColumns).textResolver(resolver).build(), read::add);
        assertThat(result.successRows()).isEqualTo(1L);
        assertThat(result.errors()).isEmpty();
        assertThat(read.get(0).get("id", Long.class)).isEqualTo(7L);
        assertThat(read.get(0).get("title", String.class)).isEqualTo("本地化");
        assertThat(read.get(0).get("status", Status.class)).isEqualTo(Status.INACTIVE);

        // 用解析后的字面表头导入也成功，证明导出单元格写的是"编号/状态/标题"和“停用”
        List<ExcelColumn<?>> literalColumns = List.of(
                ExcelColumn.<DetailRow>builder("id").header("编号").valueType(Long.class).build(),
                ExcelColumn.<DetailRow>builder("status").header("状态").enumMapping(EnumMapping.builder(Status.class)
                        .option(Status.ACTIVE, "启用").option(Status.INACTIVE, "停用").build()).build(),
                ExcelColumn.<DetailRow>builder("title").header("标题").valueType(String.class).build());
        List<ImportedRow> literalRead = new ArrayList<>();
        importer.importExcel(new ByteArrayInputStream(xlsx), ImportOptions.builder(literalColumns).build(), literalRead::add);
        assertThat(literalRead).hasSize(1);
        assertThat(literalRead.get(0).get("status", Status.class)).isEqualTo(Status.INACTIVE);
        assertThat(literalRead.get(0).get("title", String.class)).isEqualTo("本地化");
    }

    /** 分页数据源每页只拉取一次、按页顺序消费，空页结束；空数据集仅输出表头且回读零行。 */
    @Test
    void consumesPagedDataSourcePageByPageAndAllowsEmptyDataset() throws Exception {
        List<DetailRow> all = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            all.add(new DetailRow(i + 1L, "第" + (i + 1) + "行", BigDecimal.valueOf(i).add(new BigDecimal("0.10")),
                    LocalDateTime.of(2024, 1, 1, 0, 0).plusHours(i), i % 2 == 0 ? Status.ACTIVE : Status.INACTIVE, null));
        }
        List<Integer> requestedPages = new ArrayList<>();
        List<Integer> requestedSizes = new ArrayList<>();
        PagedDataSource<DetailRow> source = (pageIndex, pageSize) -> {
            requestedPages.add(pageIndex);
            requestedSizes.add(pageSize);
            int from = pageIndex * pageSize;
            if (from >= all.size()) {
                return List.of();
            }
            return all.subList(from, Math.min(from + pageSize, all.size()));
        };
        EnumMapping<Status> mapping = EnumMapping.builder(Status.class)
                .option(Status.ACTIVE, "启用").option(Status.INACTIVE, "停用").build();
        List<ExcelColumn<?>> columns = List.of(
                ExcelColumn.<DetailRow>builder("id").header("编号").required().valueType(Long.class).valueExtractor(DetailRow::id).build(),
                ExcelColumn.<DetailRow>builder("title").header("名称").valueType(String.class).valueExtractor(DetailRow::title).build(),
                ExcelColumn.<DetailRow>builder("amount").header("金额").valueType(BigDecimal.class).valueExtractor(DetailRow::amount).build(),
                ExcelColumn.<DetailRow>builder("occurredAt").header("时间").valueType(LocalDateTime.class).valueExtractor(DetailRow::occurredAt).build(),
                ExcelColumn.<DetailRow>builder("status").header("状态").enumMapping(mapping).valueExtractor(DetailRow::status).build());
        ExportSheet<DetailRow> paged = ExportSheet.builder("分页", columns, source).pageSize(3).build();
        ExportSheet<DetailRow> empty = ExportSheet.<DetailRow>builder("空表", columns, (pageIndex, pageSize) -> List.of()).pageSize(3).build();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ExportResult exportResult = exporter.export(out, ExportOptions.builder(paged, empty).build());
        assertThat(exportResult.totalRows()).isEqualTo(7L);
        assertThat(requestedPages).containsExactly(0, 1, 2, 3);
        assertThat(requestedSizes).containsOnly(3);

        // 回读分页表：7 行全部按序到达，行号为 2..8
        List<ImportedRow> read = new ArrayList<>();
        ImportResult pagedResult = importer.importExcel(new ByteArrayInputStream(out.toByteArray()),
                ImportOptions.builder(columns).sheetName("分页").build(), read::add);
        assertThat(pagedResult.successRows()).isEqualTo(7L);
        assertThat(pagedResult.errors()).isEmpty();
        assertThat(read).hasSize(7);
        for (int i = 0; i < 7; i++) {
            assertThat(read.get(i).rowNumber()).isEqualTo(i + 2);
            assertThat(read.get(i).get("id", Long.class)).isEqualTo(i + 1L);
            assertThat(read.get(i).get("title", String.class)).isEqualTo("第" + (i + 1) + "行");
            assertThat(read.get(i).get("amount", BigDecimal.class)).isEqualByComparingTo(BigDecimal.valueOf(i).add(new BigDecimal("0.10")));
            assertThat(read.get(i).get("status", Status.class)).isEqualTo(i % 2 == 0 ? Status.ACTIVE : Status.INACTIVE);
        }

        // 回读空表：只有表头，零数据行，不产生错误
        List<ImportedRow> emptyRead = new ArrayList<>();
        ImportResult emptyResult = importer.importExcel(new ByteArrayInputStream(out.toByteArray()),
                ImportOptions.builder(columns).sheetName("空表").build(), emptyRead::add);
        assertThat(emptyResult.totalRows()).isZero();
        assertThat(emptyResult.successRows()).isZero();
        assertThat(emptyResult.failedRows()).isZero();
        assertThat(emptyResult.errorCount()).isZero();
        assertThat(emptyResult.errors()).isEmpty();
        assertThat(emptyRead).isEmpty();
    }

    /** 自定义 CellConverter 分别用于导出格式化与导入解析，且上下文提供明确时区与行号。 */
    @Test
    void usesCustomConverterForExportFormatAndImportParsing() throws Exception {
        CellConverter<BigDecimal> converter = new CellConverter<>() {
            /** 导入：把“¥12.50”解析为 BigDecimal，并断言上下文参数可见。 */
            @Override
            public BigDecimal convert(ReadCellContext context) throws CellConversionException {
                assertThat(context.rowNumber()).isGreaterThanOrEqualTo(2);
                assertThat(context.zoneId()).isEqualTo(ZoneId.of("Asia/Shanghai"));
                String text = context.textValue();
                if (text == null || !text.startsWith("¥")) {
                    throw new CellConversionException(ExcelRowErrorCode.INVALID_NUMBER, "BigDecimal", "CUSTOM");
                }
                return new BigDecimal(text.substring(1));
            }

            /** 导出：输出带货币符号的文本。 */
            @Override
            public Object format(Object value, com.snail.platform.framework.excel.convert.WriteCellContext context) {
                return "¥" + value;
            }
        };
        List<DetailRow> rows = List.of(new DetailRow(1L, "转换", new BigDecimal("12.50"), LocalDateTime.of(2024, 1, 1, 0, 0), Status.ACTIVE, null));
        ExcelColumn<DetailRow> amountColumn = ExcelColumn.<DetailRow>builder("amount").header("金额").valueType(BigDecimal.class)
                .converter(converter).valueExtractor(DetailRow::amount).build();
        ExportSheet<DetailRow> sheet = ExportSheet.builder("转换", List.of(amountColumn), (pageIndex, pageSize) -> pageIndex == 0 ? rows : List.of()).build();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        exporter.export(out, ExportOptions.builder(sheet).build());

        List<ImportedRow> read = new ArrayList<>();
        ImportResult result = importer.importExcel(new ByteArrayInputStream(out.toByteArray()),
                ImportOptions.builder(amountColumn).zoneId(ZoneId.of("Asia/Shanghai")).build(), read::add);
        assertThat(result.successRows()).isEqualTo(1L);
        assertThat(result.errors()).isEmpty();
        assertThat(read.get(0).get("amount", BigDecimal.class)).isEqualTo(new BigDecimal("12.50"));
    }

    /** 数据源抛出运行时异常时导出以稳定的数据源错误码失败，不泄漏底层引擎异常。 */
    @Test
    void wrapsPagedDataSourceFailureAsStableExcelError() {
        AtomicInteger calls = new AtomicInteger();
        PagedDataSource<DetailRow> broken = (pageIndex, pageSize) -> {
            calls.incrementAndGet();
            throw new IllegalStateException("数据库连接中断");
        };
        List<ExcelColumn<?>> columns = List.of(
                ExcelColumn.<DetailRow>builder("id").header("编号").valueType(Long.class).valueExtractor(DetailRow::id).build());
        ExportSheet<DetailRow> sheet = ExportSheet.builder("坏数据源", columns, broken).build();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertThatThrownBy(() -> exporter.export(out, ExportOptions.builder(sheet).build()))
                .isInstanceOf(ExcelExportException.class)
                .satisfies(error -> assertThat(((ExcelException) error).getErrorCode().code()).isEqualTo("EXCEL_DATA_SOURCE_ERROR"));
        assertThat(calls).hasValue(1);
    }
}
