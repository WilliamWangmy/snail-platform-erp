package com.snail.platform.framework.excel;

import cn.idev.excel.ExcelReader;
import cn.idev.excel.FastExcel;
import cn.idev.excel.enums.ReadDefaultReturnEnum;
import cn.idev.excel.read.metadata.ReadSheet;
import cn.idev.excel.support.ExcelTypeEnum;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * 流式 xlsx 导入入口。
 *
 * <p>公开 API 不依赖 Servlet、数据库或 FastExcel 类型，只暴露框架自有模型。调用方传入的
 * {@link InputStream} 由本类以有界拷贝方式读完，但不会关闭它；框架内部临时文件在任务结束后清理。
 * {@link #importExcel(Path, ImportOptions, Consumer)} 直接读取调用方管理的临时文件，不删除也不改写它。
 * 解析器仅读取缓存值、从不计算公式。</p>
 */
public final class ExcelImporter {

    /** 有界复制输入时使用的缓冲区大小。 */
    private static final int COPY_BUFFER_SIZE = 8192;
    /** 自读 workbook.xml 判断 1904 日期系统时最多读取的字节数（workbookPr 位于文档开头附近）。 */
    private static final int WORKBOOK_XML_HEAD_LIMIT = 1024 * 1024;

    /** 创建无状态导入器；每次导入的上下文独立，实例可复用。 */
    public ExcelImporter() {
    }

    /**
     * 流式导入 xlsx 的首个或指定 Sheet，逐行回调成功记录；数据错误收集到返回结果中。
     *
     * @param input xlsx 输入流，由调用方拥有并负责关闭，本方法不会关闭它
     * @param options 导入选项（列声明、Sheet、表头行、策略、资源上限等）
     * @param consumer 成功行消费者；抛出异常将终止导入并包装为引擎错误
     * @return 导入统计、有限行错误与截断标记
     * @throws ExcelImportException 文件非法/不安全、结构错误、资源超限、超时或取消
     */
    public ImportResult importExcel(InputStream input, ImportOptions options, Consumer<ImportedRow> consumer) {
        Objects.requireNonNull(input, "input");
        Objects.requireNonNull(options, "options");
        Objects.requireNonNull(consumer, "consumer");
        TaskGuard guard = new TaskGuard(options.cancellationToken(), options.limits());
        Path temp = null;
        try {
            guard.checkpoint();
            temp = spoolInput(input, options, guard);
            guard.checkpoint();
            return importValidatedFile(temp, options, guard, consumer);
        } catch (TaskGuard.TaskAbortedException e) {
            throw new ExcelImportException(e.errorCode());
        } catch (ExcelImportException e) {
            throw e;
        } catch (ExcelException e) {
            throw new ExcelImportException(e.getErrorCode(), e);
        } catch (IOException e) {
            throw new ExcelImportException(ExcelErrorCode.IO_ERROR, e);
        } catch (RuntimeException e) {
            throw translateEngineFailure(e);
        } finally {
            deleteQuietly(temp);
        }
    }

    /**
     * 导入由调用方管理的 xlsx 文件，只以只读方式访问，任务结束后不删除、不改写该文件及其时间戳。
     *
     * <p>仍执行与输入流入口相同的字节数上限、ZIP 预检与结构限制；框架自己的引擎缓冲与句柄在任务结束时关闭。</p>
     *
     * @param file 调用方管理的 xlsx 文件路径
     * @param options 导入选项（列声明、Sheet、表头行、策略、资源上限等）
     * @param consumer 成功行消费者；抛出异常将终止导入并包装为引擎错误
     * @return 导入统计、有限行错误与截断标记
     * @throws ExcelImportException 文件非法/不安全、结构错误、资源超限、超时或取消
     */
    public ImportResult importExcel(Path file, ImportOptions options, Consumer<ImportedRow> consumer) {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(options, "options");
        Objects.requireNonNull(consumer, "consumer");
        TaskGuard guard = new TaskGuard(options.cancellationToken(), options.limits());
        return importValidatedFile(file, options, guard, consumer);
    }

    /**
     * 对已经位于受控路径上的 xlsx 执行大小检查、ZIP 预检、结构限制与引擎读取，并统一翻译异常；
     * 不拥有、不删除传入文件。
     *
     * @param file 待读取的 xlsx 路径（框架临时文件或调用方管理的文件）
     * @param options 导入选项
     * @param guard 任务检查器
     * @param consumer 成功行消费者
     * @return 导入结果
     */
    private static ImportResult importValidatedFile(Path file, ImportOptions options, TaskGuard guard,
                                                    Consumer<ImportedRow> consumer) {
        ExcelLimits limits = options.limits();
        try {
            guard.checkpoint();
            long inputBytes = Files.size(file);
            if (inputBytes > limits.maxInputBytes()) {
                throw new ExcelImportException(ExcelErrorCode.INPUT_TOO_LARGE, limits.maxInputBytes());
            }
            ZipPreflight.checkMagic(ZipPreflight.readHead(file));
            ZipPreflight.check(file, inputBytes, limits, guard);
            boolean date1904 = readDate1904(file);
            return readWorkbook(file, options, date1904, guard, consumer);
        } catch (TaskGuard.TaskAbortedException e) {
            throw new ExcelImportException(e.errorCode());
        } catch (ExcelImportException e) {
            throw e;
        } catch (ExcelException e) {
            throw new ExcelImportException(e.getErrorCode(), e);
        } catch (IOException e) {
            throw new ExcelImportException(ExcelErrorCode.IO_ERROR, e);
        } catch (RuntimeException e) {
            throw translateEngineFailure(e);
        }
    }

    /**
     * 把调用方输入流有界复制到框架临时文件，便于 ZIP 预检与安全随机访问；不关闭输入流。
     *
     * @param input 调用方输入流
     * @param options 导入选项（临时目录与输入大小上限）
     * @param guard 任务检查器
     * @return 新建的临时 xlsx 文件，失败时已清理
     * @throws IOException 读取或写入失败
     */
    private static Path spoolInput(InputStream input, ImportOptions options, TaskGuard guard) throws IOException {
        ExcelLimits limits = options.limits();
        Path dir = options.tempDirectory();
        Path temp = dir == null ? Files.createTempFile("snail-excel-in-", ".xlsx")
                : Files.createTempFile(dir, "snail-excel-in-", ".xlsx");
        boolean success = false;
        try (OutputStream out = Files.newOutputStream(temp)) {
            byte[] buffer = new byte[COPY_BUFFER_SIZE];
            long total = 0;
            int read;
            while ((read = input.read(buffer)) != -1) {
                guard.checkpoint();
                total += read;
                if (total > limits.maxInputBytes()) {
                    throw new ExcelImportException(ExcelErrorCode.INPUT_TOO_LARGE, limits.maxInputBytes());
                }
                out.write(buffer, 0, read);
            }
            out.flush();
            success = true;
            return temp;
        } finally {
            if (!success) {
                deleteQuietly(temp);
            }
        }
    }

    /**
     * 从已通过预检的 xlsx 中自读 workbook.xml 判断是否使用 1904 日期系统；解析失败按 1900 处理，由引擎报告结构错误。
     *
     * @param xlsx 临时 xlsx 文件
     * @return 是否 1904 日期系统
     */
    private static boolean readDate1904(Path xlsx) {
        try (ZipFile zip = new ZipFile(xlsx.toFile())) {
            ZipEntry entry = zip.getEntry("xl/workbook.xml");
            if (entry == null) {
                return false;
            }
            try (InputStream in = zip.getInputStream(entry)) {
                byte[] head = in.readNBytes(WORKBOOK_XML_HEAD_LIMIT);
                XMLInputFactory factory = ZipPreflight.newXmlInputFactory();
                XMLStreamReader reader = null;
                try {
                    // 不指定编码，按 BOM/XML 声明识别 UTF-8、UTF-16 等合法 OOXML 编码
                    reader = factory.createXMLStreamReader(new ByteArrayInputStream(head));
                    while (reader.hasNext()) {
                        if (reader.next() == XMLStreamConstants.START_ELEMENT
                                && "workbookPr".equals(reader.getLocalName())) {
                            String value = reader.getAttributeValue(null, "date1904");
                            return "1".equals(value) || "true".equalsIgnoreCase(value);
                        }
                    }
                    return false;
                } catch (XMLStreamException e) {
                    return false;
                } finally {
                    if (reader != null) {
                        try {
                            reader.close();
                        } catch (XMLStreamException ignored) {
                            // 解析已结束或异常退出，关闭失败不覆盖结果
                        }
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /**
     * 用 FastExcel 在临时文件上流式读取目标 Sheet；先校验 Sheet 存在性，避免引擎把“不存在”静默当成空表。
     *
     * @param temp 已预检的临时文件
     * @param options 导入选项
     * @param date1904 是否 1904 日期系统
     * @param guard 任务检查器
     * @param consumer 成功行消费者
     * @return 导入结果
     */
    private static ImportResult readWorkbook(Path temp, ImportOptions options, boolean date1904,
                                             TaskGuard guard, Consumer<ImportedRow> consumer) {
        ImportRowListener listener = new ImportRowListener(options, options.limits(), date1904, guard, consumer);
        ExcelReader reader = null;
        try {
            reader = FastExcel.read(temp.toFile(), listener)
                    .excelType(ExcelTypeEnum.XLSX)
                    .autoTrim(false)
                    .autoCloseStream(false)
                    // 需要读取单元格类型、公式与错误标记，不能让引擎默认降级为“列下标→字符串”
                    .readDefaultReturn(ReadDefaultReturnEnum.READ_CELL_DATA)
                    .headRowNumber(0)
                    .ignoreEmptyRow(false)
                    .build();
            List<ReadSheet> sheets = reader.excelExecutor().sheetList();
            if (sheets == null || sheets.isEmpty()) {
                throw new ExcelImportException(ExcelErrorCode.SHEET_NOT_FOUND, 0);
            }
            // 即使只读取其中一个 Sheet，也限制工作簿声明的 Sheet 总数，避免异常工作簿放大后续解析成本
            if (sheets.size() > options.limits().maxSheets()) {
                throw new ExcelImportException(ExcelErrorCode.SHEET_LIMIT_EXCEEDED,
                        options.limits().maxSheets());
            }
            int index;
            String name;
            if (options.sheetName() != null) {
                index = -1;
                for (int i = 0; i < sheets.size(); i++) {
                    if (options.sheetName().equals(sheets.get(i).getSheetName())) {
                        index = i;
                        break;
                    }
                }
                if (index < 0) {
                    throw new ExcelImportException(ExcelErrorCode.SHEET_NOT_FOUND, options.sheetName());
                }
                name = options.sheetName();
            } else {
                index = options.sheetIndex() == null ? 0 : options.sheetIndex();
                if (index < 0 || index >= sheets.size()) {
                    throw new ExcelImportException(ExcelErrorCode.SHEET_NOT_FOUND, index);
                }
                name = sheets.get(index).getSheetName();
                if (name == null) {
                    name = "Sheet" + (index + 1);
                }
            }
            listener.prepare(index, name);
            reader.read(FastExcel.readSheet(index).headRowNumber(0).build());
            return listener.result();
        } finally {
            if (reader != null) {
                try {
                    reader.finish();
                } catch (RuntimeException ignored) {
                    // 读取阶段异常已由外层转换，收尾异常不覆盖原始错误
                }
                try {
                    reader.close();
                } catch (Exception ignored) {
                    // 临时文件即将删除，关闭失败不影响结果
                }
            }
        }
    }

    /**
     * 解包引擎可能包裹的取消/框架异常；其余异常统一归类为引擎错误并保留原因链。
     *
     * @param error 捕获的运行时异常
     * @return 对外导入异常
     */
    private static ExcelImportException translateEngineFailure(RuntimeException error) {
        Throwable current = error;
        for (int depth = 0; current != null && depth < 32; depth++) {
            if (current instanceof TaskGuard.TaskAbortedException aborted) {
                return new ExcelImportException(aborted.errorCode(), error);
            }
            if (current instanceof ExcelException excel) {
                return new ExcelImportException(excel.getErrorCode(), error);
            }
            if (current == current.getCause()) {
                break;
            }
            current = current.getCause();
        }
        return new ExcelImportException(ExcelErrorCode.ENGINE_ERROR, error);
    }

    /**
     * 静默删除框架临时文件。
     *
     * @param path 待删除路径，可为 null
     */
    private static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ignored) {
            // 清理失败不应覆盖业务结果；临时目录由系统回收
        }
    }
}
