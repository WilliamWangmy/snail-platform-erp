package com.snail.platform.framework.excel;

import cn.idev.excel.ExcelWriter;
import cn.idev.excel.FastExcel;
import cn.idev.excel.support.ExcelTypeEnum;
import cn.idev.excel.write.metadata.WriteSheet;
import com.snail.platform.framework.excel.convert.CellConversionException;
import com.snail.platform.framework.excel.convert.WriteCellContext;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 首期流式 xlsx 导出器：按 Sheet 声明与分页数据源逐页写入受控临时文件，校验输出大小后再复制给调用方。
 *
 * <p>不绑定 Servlet、数据库或具体引擎类型；公开方法只接受 {@link OutputStream} 与选项模型。调用方的输出流不会被关闭。
 * 失败时可能已向输出流写入部分字节，调用方应只在返回成功后提交响应。</p>
 */
public final class ExcelExporter {

    /** 流复制缓冲区大小。 */
    private static final int COPY_BUFFER_SIZE = 8192;
    /** 公式危险首字符集合：=、+、-、@、制表符、回车、换行。 */
    private static final String DANGEROUS_PREFIXES = "=+-@\t\r\n";

    /**
     * 创建无状态导出器，可被多个线程复用。
     */
    public ExcelExporter() {
    }

    /**
     * 导出多个 Sheet 的 xlsx 到调用方输出流；不关闭该流，临时文件在返回或异常后清理。
     *
     * @param target 调用方提供的输出流
     * @param options 导出选项（Sheet、列、分页数据源、限制等）
     * @return 实际写出的 Sheet 名称与数据行总数
     * @throws ExcelExportException 资源超限、数据转换失败、公式注入拒绝、取消/超时或 IO 失败时抛出
     * @throws IllegalArgumentException 参数为 null 时抛出
     */
    public ExportResult export(OutputStream target, ExportOptions options) {
        Objects.requireNonNull(target, "target must not be null");
        Objects.requireNonNull(options, "options must not be null");
        TaskGuard guard = new TaskGuard(options.cancellationToken(), options.limits());
        Path temp = null;
        try {
            guard.checkpoint();
            temp = createTempFile(options);
            long totalRows = writeWorkbook(temp, options, guard);
            guard.checkpoint();
            copyToTarget(temp, target, options.limits(), guard);
            List<String> sheetNames = options.sheets().stream().map(ExportSheet::sheetName).toList();
            return new ExportResult(sheetNames, totalRows);
        } catch (TaskGuard.TaskAbortedException e) {
            throw new ExcelExportException(e.errorCode());
        } catch (ExcelExportException e) {
            throw e;
        } catch (ExcelException e) {
            // 保留框架错误码，统一归为导出异常类型但不复制底层引擎消息
            throw new ExcelExportException(e.getErrorCode(), e);
        } catch (IOException e) {
            throw new ExcelExportException(ExcelErrorCode.IO_ERROR, e);
        } catch (RuntimeException e) {
            throw new ExcelExportException(ExcelErrorCode.ENGINE_ERROR, e);
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // 清理失败不影响主结果；临时文件名随机且不含业务数据
                }
            }
        }
    }

    /**
     * 在受控目录创建随机命名临时 xlsx；优先使用选项指定的目录，否则使用 JVM 临时目录。
     *
     * @param options 导出选项
     * @return 新建的空临时文件路径
     * @throws IOException 目录不可用或创建失败
     */
    private Path createTempFile(ExportOptions options) throws IOException {
        Path directory = options.tempDirectory();
        if (directory == null) {
            return Files.createTempFile("snail-excel-out-", ".xlsx");
        }
        // 不以 createDirectories 静默创建，避免把配置错误或不可信路径扩大为文件系统写入
        return Files.createTempFile(directory, "snail-excel-out-", ".xlsx");
    }

    /**
     * 把全部 Sheet 写入临时 xlsx，返回写出的数据行总数。
     *
     * @param temp 临时输出文件
     * @param options 导出选项
     * @param guard 超时/取消检查器
     * @return 数据行总数（不含表头）
     * @throws IOException 输出流打开/关闭失败
     */
    private long writeWorkbook(Path temp, ExportOptions options, TaskGuard guard) throws IOException {
        try (OutputStream fileOut = new BufferedOutputStream(Files.newOutputStream(temp,
                StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING))) {
            ExcelWriter writer = FastExcel.write(fileOut).excelType(ExcelTypeEnum.XLSX)
                    .autoCloseStream(false).build();
            boolean finished = false;
            try {
                // 关闭引擎默认裁剪，保留单元格首尾空格；字符串按字面文本写出
                writer.writeContext().writeWorkbookHolder().getWriteWorkbook().setAutoTrim(false);
                long totalRows = 0L;
                List<ExportSheet<?>> sheets = options.sheets();
                for (int sheetIndex = 0; sheetIndex < sheets.size(); sheetIndex++) {
                    totalRows += writeSheet(writer, sheetIndex, sheets.get(sheetIndex), options, guard);
                }
                writer.finish();
                finished = true;
                return totalRows;
            } finally {
                if (!finished) {
                    // 异常路径尽力释放写出器持有的资源；部分写入的文件随后由外层删除
                    try {
                        writer.finish();
                    } catch (RuntimeException ignored) {
                        // 原始异常更重要，忽略收尾异常
                    }
                }
            }
        }
    }

    /**
     * 写入一个 Sheet：先写声明表头，再逐页拉取并转换数据，每页写完即丢弃。
     *
     * @param writer 已打开的写出器
     * @param sheetIndex Sheet 索引（0 开始）
     * @param sheet 导出 Sheet 声明
     * @param options 导出选项
     * @param guard 超时/取消检查器
     * @return 本 Sheet 写出的数据行数
     */
    private long writeSheet(ExcelWriter writer, int sheetIndex, ExportSheet<?> sheet, ExportOptions options,
                            TaskGuard guard) {
        List<ExcelColumn<?>> columns = sheet.columns();
        List<List<String>> head = new ArrayList<>(columns.size());
        for (ExcelColumn<?> column : columns) {
            String header = column.resolvedHeader(options.textResolver());
            head.add(List.of(header));
        }
        WriteSheet writeSheet = FastExcel.writerSheet(sheetIndex, sheet.sheetName()).head(head)
                .registerWriteHandler(new ColumnWidthHandler(columns)).build();
        return writePages(writer, writeSheet, sheet, options, guard);
    }

    /**
     * 逐页拉取数据源、转换列值并写入当前 Sheet。
     *
     * @param writer 已打开的写出器
     * @param writeSheet 引擎无关的 Sheet 写入元数据（仅本类内部使用引擎类型）
     * @param sheet 导出 Sheet 声明
     * @param options 导出选项
     * @param guard 超时/取消检查器
     * @param <T> 行数据类型
     * @return 本 Sheet 写出的数据行数
     */
    private <T> long writePages(ExcelWriter writer, WriteSheet writeSheet, ExportSheet<T> sheet,
                                ExportOptions options, TaskGuard guard) {
        ExcelLimits limits = options.limits();
        PagedDataSource<T> dataSource = sheet.dataSource();
        List<ExcelColumn<?>> columns = sheet.columns();
        int pageSize = sheet.pageSize();
        long rowsWritten = 0L;
        int pageIndex = 0;
        while (true) {
            guard.checkpoint();
            List<T> page;
            try {
                page = dataSource.nextPage(pageIndex++, pageSize);
            } catch (RuntimeException e) {
                if (e instanceof TaskGuard.TaskAbortedException || e instanceof ExcelException) {
                    throw e;
                }
                throw new ExcelExportException(ExcelErrorCode.DATA_SOURCE_ERROR, e);
            }
            if (page == null || page.isEmpty()) {
                if (rowsWritten == 0L) {
                    // 空数据源也必须落盘当前 Sheet 与表头；引擎仅在 write 调用时初始化工作表与表头
                    writer.write(new ArrayList<List<Object>>(), writeSheet);
                }
                return rowsWritten;
            }
            if (page.size() > limits.maxRows() - rowsWritten) {
                throw new ExcelExportException(ExcelErrorCode.ROW_LIMIT_EXCEEDED, limits.maxRows());
            }
            List<List<Object>> rows = new ArrayList<>(page.size());
            for (T item : page) {
                guard.checkpoint();
                long excelRowNumber = rowsWritten + 2L;
                rows.add(convertRow(sheet, item, excelRowNumber, columns, options, guard));
                rowsWritten++;
            }
            // 只保留当前页的引擎写入缓冲，下一页开始前当前页可被回收
            writer.write(rows, writeSheet);
            guard.checkpoint();
        }
    }

    /**
     * 将一行业务对象按声明列顺序转换为引擎可写的值，统一处理空值、类型转换、公式注入与文本上限。
     *
     * @param sheet 当前 Sheet 声明
     * @param item 业务行对象
     * @param excelRowNumber Excel 行号（1 开始，首条数据为 2）
     * @param columns 声明列
     * @param options 导出选项
     * @param guard 检查器
     * @param <T> 行数据类型
     * @return 与声明列等长的值列表
     */
    private <T> List<Object> convertRow(ExportSheet<T> sheet, T item, long excelRowNumber,
                                        List<ExcelColumn<?>> columns, ExportOptions options, TaskGuard guard) {
        Object[] rawValues = rawValues(sheet, item, columns);
        if (rawValues == null || rawValues.length != columns.size()) {
            throw new ExcelExportException(ExcelErrorCode.CONVERSION_FAILED,
                    rawValues == null ? 0 : rawValues.length, columns.size());
        }
        List<Object> converted = new ArrayList<>(columns.size());
        for (int columnIndex = 0; columnIndex < columns.size(); columnIndex++) {
            guard.checkpoint();
            ExcelColumn<?> column = columns.get(columnIndex);
            Object value;
            try {
                // 导出上下文只暴露列、行号、显式时区与文本解析器，不向转换器泄露引擎对象
                WriteCellContext context = new WriteCellContext(column, (int) excelRowNumber, columnIndex,
                        options.zoneId(), options.textResolver());
                value = CellCodec.encode(column, rawValues[columnIndex],
                        context);
            } catch (CellConversionException e) {
                // 转换器错误只暴露列标识与稳定行级错误码，不携带原始业务值
                throw new ExcelExportException(ExcelErrorCode.CONVERSION_FAILED, e, column.id(), e.errorCode());
            }
            if (value instanceof String text) {
                if (text.length() > options.limits().maxTextLength()) {
                    throw new ExcelExportException(ExcelErrorCode.TEXT_TOO_LONG,
                            options.limits().maxTextLength(), text.length());
                }
                if (hasIllegalXmlChar(text)) {
                    throw new ExcelExportException(ExcelErrorCode.ILLEGAL_CHARACTER, column.id());
                }
                value = applyFormulaPolicy(text, column, options.formulaInjectionPolicy());
            }
            converted.add(value);
        }
        return converted;
    }

    /**
     * 取出一行业务对象的原始列值：优先使用整行映射函数，否则回退到每列的 valueExtractor。
     *
     * @param sheet 当前 Sheet 声明
     * @param item 业务行对象
     * @param columns 声明列
     * @param <T> 行数据类型
     * @return 与声明列等长的原始值数组，值本身仍可为 null
     */
    private <T> Object[] rawValues(ExportSheet<T> sheet, T item, List<ExcelColumn<?>> columns) {
        if (sheet.valuesMapper() == null) {
            Object[] values = new Object[columns.size()];
            for (int index = 0; index < columns.size(); index++) {
                ExcelColumn<?> column = columns.get(index);
                java.util.function.Function<?, ?> extractor = column.valueExtractor();
                if (extractor == null) {
                    throw new ExcelExportException(ExcelErrorCode.CONVERSION_FAILED, column.id());
                }
                try {
                    values[index] = extractValue(extractor, item);
                } catch (RuntimeException e) {
                    if (e instanceof TaskGuard.TaskAbortedException || e instanceof ExcelException) {
                        throw e;
                    }
                    throw new ExcelExportException(ExcelErrorCode.CONVERSION_FAILED, e, column.id());
                }
            }
            return values;
        }
        try {
            return sheet.valuesMapper().apply(item);
        } catch (RuntimeException e) {
            if (e instanceof TaskGuard.TaskAbortedException || e instanceof ExcelException) {
                throw e;
            }
            throw new ExcelExportException(ExcelErrorCode.CONVERSION_FAILED, e, "valuesMapper");
        }
    }

    /**
     * 以泛型通配方式调用列提取函数，调用方已按列类型约束了值提取器。
     *
     * @param extractor 列值提取函数
     * @param item 业务行对象
     * @param <T> 行数据类型
     * @return 原始列值
     */
    @SuppressWarnings("unchecked")
    private static <T> Object extractValue(java.util.function.Function<?, ?> extractor, T item) {
        return ((java.util.function.Function<T, ?>) extractor).apply(item);
    }

    /**
     * 按公式注入策略处理字符串：默认在危险前缀前加单引号文本化，REJECT 策略直接拒绝。
     *
     * @param text 已编码的字符串值
     * @param column 列定义（用于安全定位参数）
     * @param policy 公式注入策略
     * @return 安全文本
     */
    private String applyFormulaPolicy(String text, ExcelColumn<?> column, FormulaInjectionPolicy policy) {
        if (text.isEmpty() || DANGEROUS_PREFIXES.indexOf(text.charAt(0)) < 0) {
            return text;
        }
        if (policy == FormulaInjectionPolicy.REJECT) {
            throw new ExcelExportException(ExcelErrorCode.FORMULA_INJECTION_REJECTED, column.id());
        }
        return "'" + text;
    }

    /**
     * 检测 Excel/XML 不允许的字符：除制表、换行、回车外的 C0 控制字符、非法码点与未配对代理项。
     *
     * @param text 待写字符串
     * @return true 表示包含非法字符
     */
    private static boolean hasIllegalXmlChar(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\t' || c == '\n' || c == '\r') {
                continue;
            }
            if (c < 0x20 || c == 0xFFFE || c == 0xFFFF) {
                return true;
            }
            if (Character.isHighSurrogate(c)) {
                if (i + 1 >= text.length() || !Character.isLowSurrogate(text.charAt(i + 1))) {
                    return true;
                }
                i++;
            } else if (Character.isLowSurrogate(c)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 把已完成的受控临时 xlsx 有界复制到调用方输出流并刷新，不关闭调用方流。
     *
     * @param temp 临时 xlsx
     * @param target 调用方输出流
     * @param limits 资源上限（输出字节上限）
     * @param guard 超时/取消检查器
     * @throws IOException 读取临时文件或写目标流失败
     */
    private void copyToTarget(Path temp, OutputStream target, ExcelLimits limits, TaskGuard guard) throws IOException {
        long outputBytes = 0L;
        byte[] buffer = new byte[COPY_BUFFER_SIZE];
        try (InputStream in = Files.newInputStream(temp)) {
            int read;
            while ((read = in.read(buffer)) != -1) {
                guard.checkpoint();
                outputBytes += read;
                if (outputBytes > limits.maxOutputBytes()) {
                    throw new ExcelExportException(ExcelErrorCode.OUTPUT_TOO_LARGE, limits.maxOutputBytes());
                }
                target.write(buffer, 0, read);
            }
        }
        target.flush();
    }
}
