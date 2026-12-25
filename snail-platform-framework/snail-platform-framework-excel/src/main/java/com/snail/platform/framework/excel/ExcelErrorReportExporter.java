package com.snail.platform.framework.excel;

import java.io.OutputStream;
import java.util.List;
import java.util.Objects;

/**
 * 导入错误报告的流式 xlsx 导出入口：把 {@link ImportResult} 与其中有限的 {@link RowError} 转成可下载的工作簿。
 *
 * <p>报告复用 {@link ExcelExporter} 的分页写出、公式注入防护、资源上限、超时取消与临时文件清理，
 * 不把错误列表再次整体复制到堆上；错误列表超过一页时由导出器逐页拉取。报告包含“导入汇总”和“错误明细”两个 Sheet：
 * 汇总保留行数统计与错误是否截断，明细逐条保留稳定的 Sheet/行列位置、错误码、消息 key 与安全参数，
 * 并在每行携带截断标记，避免把被截断的错误列表误读为全部错误。</p>
 */
public final class ExcelErrorReportExporter {

    /** 错误明细每页拉取的行数，避免一次构造过大的中间列表。 */
    private static final int DETAIL_PAGE_SIZE = 256;

    /** 复用的无状态导出器，报告始终通过它写出以共享安全与资源限制。 */
    private final ExcelExporter exporter = new ExcelExporter();

    /** 创建无状态错误报告导出器，实例可复用。 */
    public ExcelErrorReportExporter() {
    }

    /**
     * 使用默认选项导出错误报告。
     *
     * @param result 导入结果（不可为 null）
     * @param target 目标输出流，由调用方拥有，本方法不关闭它
     * @return 导出结果的 Sheet 名称与总行数
     */
    public ExportResult exportErrors(ImportResult result, OutputStream target) {
        return exportErrors(result, target, ErrorReportOptions.defaults());
    }

    /**
     * 按显式选项把导入结果及行错误写成 xlsx 错误报告；失败时不向目标流写出半成品，底层临时文件由导出器清理。
     *
     * @param result 导入结果（不可为 null）
     * @param target 目标输出流，由调用方拥有并负责关闭，本方法不会关闭它
     * @param options 报告导出选项（注入策略、时区、限制、取消与临时目录），不可为 null
     * @return 导出结果的 Sheet 名称与总行数
     */
    public ExportResult exportErrors(ImportResult result, OutputStream target, ErrorReportOptions options) {
        Objects.requireNonNull(result, "result");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(options, "options");
        List<RowError> errors = result.errors();
        ExportSheet<ImportResult> summarySheet = ExportSheet.<ImportResult>builder("导入汇总",
                summaryColumns(), (pageIndex, pageSize) -> pageIndex == 0 ? List.of(result) : List.of()).build();
        ExportSheet<DetailRow> detailSheet = ExportSheet.<DetailRow>builder("错误明细", detailColumns(),
                (pageIndex, pageSize) -> {
                    List<RowError> page = pageOf(errors, pageIndex, pageSize);
                    if (page.isEmpty()) {
                        return List.of();
                    }
                    boolean truncated = result.truncated();
                    // 每页只为当前错误补充截断标记，不整体复制错误列表
                    return page.stream().map(error -> new DetailRow(error, truncated)).toList();
                }).pageSize(DETAIL_PAGE_SIZE).build();
        ExportOptions exportOptions = ExportOptions.builder(summarySheet, detailSheet)
                .formulaInjectionPolicy(options.formulaInjectionPolicy())
                .zoneId(options.zoneId())
                .cancellationToken(options.cancellationToken())
                .limits(options.limits())
                .tempDirectory(options.tempDirectory())
                .build();
        return exporter.export(target, exportOptions);
    }

    /**
     * 分页截取错误列表；越界返回空列表以结束导出器的分页拉取。
     *
     * @param errors 不可变错误列表
     * @param pageIndex 0 开始的页码
     * @param pageSize 页大小
     * @return 当前页的不可变副本
     */
    private static List<RowError> pageOf(List<RowError> errors, int pageIndex, int pageSize) {
        long from = (long) pageIndex * pageSize;
        if (from >= errors.size()) {
            return List.of();
        }
        int start = (int) from;
        int end = Math.min(errors.size(), start + pageSize);
        return List.copyOf(errors.subList(start, end));
    }

    /**
     * 构造“导入汇总”列契约：一行业务统计，含错误截断标记。
     *
     * @return 汇总列定义
     */
    private static List<ExcelColumn<?>> summaryColumns() {
        return List.of(
                ExcelColumn.<ImportResult>builder("sheetName").header("Sheet名称").valueType(String.class)
                        .valueExtractor(ImportResult::sheetName).build(),
                ExcelColumn.<ImportResult>builder("sheetIndex").header("Sheet索引").valueType(Integer.class)
                        .valueExtractor(ImportResult::sheetIndex).build(),
                ExcelColumn.<ImportResult>builder("totalRows").header("总行数").valueType(Long.class)
                        .valueExtractor(ImportResult::totalRows).build(),
                ExcelColumn.<ImportResult>builder("successRows").header("成功行数").valueType(Long.class)
                        .valueExtractor(ImportResult::successRows).build(),
                ExcelColumn.<ImportResult>builder("failedRows").header("失败行数").valueType(Long.class)
                        .valueExtractor(ImportResult::failedRows).build(),
                ExcelColumn.<ImportResult>builder("errorCount").header("已收集错误数").valueType(Integer.class)
                        .valueExtractor(ImportResult::errorCount).build(),
                ExcelColumn.<ImportResult>builder("errorTruncated").header("错误是否截断").valueType(Boolean.class)
                        .valueExtractor(ImportResult::truncated).build());
    }

    /**
     * 构造“错误明细”列契约：每行定位、错误码、消息 key、安全参数与截断标记。
     *
     * @return 明细列定义
     */
    private static List<ExcelColumn<?>> detailColumns() {
        return List.of(
                ExcelColumn.<DetailRow>builder("sheetName").header("Sheet名称").valueType(String.class)
                        .valueExtractor(DetailRow::sheetName).build(),
                ExcelColumn.<DetailRow>builder("sheetIndex").header("Sheet索引").valueType(Integer.class)
                        .valueExtractor(DetailRow::sheetIndex).build(),
                ExcelColumn.<DetailRow>builder("rowNumber").header("Excel行号").valueType(Integer.class)
                        .valueExtractor(DetailRow::rowNumber).build(),
                ExcelColumn.<DetailRow>builder("columnId").header("列标识").valueType(String.class)
                        .valueExtractor(DetailRow::columnId).build(),
                ExcelColumn.<DetailRow>builder("columnIndex").header("列索引").valueType(Integer.class)
                        .valueExtractor(DetailRow::columnIndex).build(),
                ExcelColumn.<DetailRow>builder("errorCode").header("错误码").valueType(String.class)
                        .valueExtractor(DetailRow::errorCode).build(),
                ExcelColumn.<DetailRow>builder("messageKey").header("消息Key").valueType(String.class)
                        .valueExtractor(DetailRow::messageKey).build(),
                ExcelColumn.<DetailRow>builder("argCount").header("安全参数个数").valueType(Integer.class)
                        .valueExtractor(DetailRow::argCount).build(),
                ExcelColumn.<DetailRow>builder("args").header("安全参数").valueType(String.class)
                        .valueExtractor(DetailRow::args).build(),
                ExcelColumn.<DetailRow>builder("resultTruncated").header("结果已截断").valueType(Boolean.class)
                        .valueExtractor(DetailRow::resultTruncated).build());
    }

    /**
     * 把行错误的不可变安全参数按原顺序渲染为单个文本单元格；参数由框架生成，不含整格原文。
     *
     * @param error 行错误
     * @return 以 " | " 分隔的参数文本，空参数返回空串
     */
    private static String renderArgs(RowError error) {
        List<Object> args = error.args();
        if (args.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (Object arg : args) {
            if (builder.length() > 0) {
                builder.append(" | ");
            }
            builder.append(arg == null ? "" : String.valueOf(arg));
        }
        return builder.toString();
    }

    /**
     * 错误明细行视图：把不可变的行错误与所属导入结果的截断标记组合为一行的取值源。
     *
     * @param error 稳定的行错误记录
     * @param resultTruncated 产生该错误的导入结果是否已截断错误列表
     */
    private record DetailRow(RowError error, boolean resultTruncated) {

        /**
         * @return 发生错误的 Sheet 名称
         */
        String sheetName() {
            return error.sheetName();
        }

        /**
         * @return 发生错误的 Sheet 索引
         */
        int sheetIndex() {
            return error.sheetIndex();
        }

        /**
         * @return Excel 行号（1 开始）
         */
        int rowNumber() {
            return error.rowNumber();
        }

        /**
         * @return 命中的声明列标识，行级错误为 null
         */
        String columnId() {
            return error.columnId();
        }

        /**
         * @return Excel 列索引（0 开始），无法定位时为 null
         */
        Integer columnIndex() {
            return error.columnIndex();
        }

        /**
         * @return 稳定错误码
         */
        String errorCode() {
            return error.errorCode();
        }

        /**
         * @return 消息资源 key
         */
        String messageKey() {
            return error.messageKey();
        }

        /**
         * @return 安全参数个数
         */
        int argCount() {
            return error.args().size();
        }

        /**
         * @return 按原顺序渲染的安全参数文本
         */
        String args() {
            return renderArgs(error);
        }
    }
}
