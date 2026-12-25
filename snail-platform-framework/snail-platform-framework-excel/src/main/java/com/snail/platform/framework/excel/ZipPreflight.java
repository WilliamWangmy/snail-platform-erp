package com.snail.platform.framework.excel;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * xlsx 输入的安全预检：在交给流式引擎前检查 ZIP 结构、条目数、实际解压总量/压缩比、单条目解压量、
 * 宏/嵌入/外链与 XML 实体声明，并流式统计共享字符串、样式、合并单元格与累计文本规模。
 *
 * <p>不信任 ZIP 中央目录声明的大小，逐条目实际读取计数；默认限制之外只允许 OOXML 必要根目录，
 * 避免把其他 ZIP 类型或隐藏载荷当作工作簿解析。</p>
 */
final class ZipPreflight {

    /** xlsx 允许出现的根级条目名（文件或目录）。 */
    private static final Set<String> ALLOWED_ROOTS = Set.of("[Content_Types].xml", "_rels", "xl", "docProps");
    /** XML 中会导致实体扩展或外部实体解析的标记。 */
    private static final byte[][] XML_FORBIDDEN_MARKERS = {
            "<!DOCTYPE".getBytes(StandardCharsets.US_ASCII), "<!ENTITY".getBytes(StandardCharsets.US_ASCII)};
    /** 预检读取缓冲区大小。 */
    private static final int BUFFER_SIZE = 8192;

    /** 工具类不允许实例化。 */
    private ZipPreflight() {
    }

    /**
     * 打开临时 xlsx 文件并执行全部预检；任何不满足基线的输入立即抛出导入异常。
     *
     * @param file 已复制到受控临时文件的 xlsx
     * @param inputBytes 输入字节数（用于实际压缩比计算，避免除零）
     * @param limits 资源上限
     * @param guard 超时/取消检查器
     * @throws ExcelImportException 结构不安全或资源超限时抛出
     */
    static void check(Path file, long inputBytes, ExcelLimits limits, TaskGuard guard) {
        guard.checkpoint();
        try (ZipFile zip = new ZipFile(file.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            Set<String> names = new HashSet<>();
            long totalUncompressed = 0L;
            long denominator = Math.max(1L, inputBytes);
            StructureScanner structureScanner = new StructureScanner(limits, guard);
            while (entries.hasMoreElements()) {
                guard.checkpoint();
                ZipEntry entry = entries.nextElement();
                String rawName = entry.getName();
                String name = validateName(rawName);
                if (!names.add(name.toLowerCase(Locale.ROOT))) {
                    throw new ExcelImportException(ExcelErrorCode.ZIP_UNSAFE_ENTRY);
                }
                if (names.size() > limits.maxZipEntries()) {
                    throw new ExcelImportException(ExcelErrorCode.ZIP_ENTRY_COUNT_EXCEEDED, limits.maxZipEntries());
                }
                // 目录条目不计入内容；名称校验仍覆盖目录路径
                if (entry.isDirectory()) {
                    continue;
                }
                boolean scanXml = name.endsWith(".xml") || name.endsWith(".rels");
                int[] markerState = new int[XML_FORBIDDEN_MARKERS.length];
                byte[] buffer = new byte[BUFFER_SIZE];
                long entryUncompressed = 0L;
                try (InputStream in = zip.getInputStream(entry)) {
                    int read;
                    while ((read = in.read(buffer)) != -1) {
                        guard.checkpoint();
                        entryUncompressed += read;
                        if (entryUncompressed > limits.maxSingleEntryUncompressedBytes()) {
                            throw new ExcelImportException(ExcelErrorCode.ZIP_ENTRY_UNCOMPRESSED_SIZE_EXCEEDED,
                                    limits.maxSingleEntryUncompressedBytes());
                        }
                        totalUncompressed += read;
                        if (totalUncompressed > limits.maxUncompressedBytes()) {
                            throw new ExcelImportException(ExcelErrorCode.ZIP_UNCOMPRESSED_SIZE_EXCEEDED,
                                    limits.maxUncompressedBytes());
                        }
                        if ((double) totalUncompressed / denominator > limits.maxCompressionRatio()) {
                            throw new ExcelImportException(ExcelErrorCode.ZIP_COMPRESSION_RATIO_EXCEEDED,
                                    limits.maxCompressionRatio());
                        }
                        if (scanXml) {
                            scanForbiddenMarkers(buffer, read, markerState);
                        }
                    }
                }
                structureScanner.scanIfStructural(zip, entry, name);
            }
            if (!names.contains("[content_types].xml") || !names.contains("xl/workbook.xml")) {
                throw new ExcelImportException(ExcelErrorCode.UNSUPPORTED_FORMAT);
            }
        } catch (ExcelImportException e) {
            throw e;
        } catch (IOException | IllegalArgumentException e) {
            // ZIP 损坏或条目名非法统一归类为无效 xlsx，不把本机路径或底层文本暴露到消息中
            throw new ExcelImportException(ExcelErrorCode.INVALID_FILE, e);
        }
    }

    /**
     * 校验条目路径与扩展名安全策略，返回规范化（反斜杠改斜杠）的名称。
     *
     * @param rawName 原始条目名
     * @return 规范化名称
     */
    private static String validateName(String rawName) {
        if (rawName == null || rawName.isEmpty() || rawName.indexOf('\0') >= 0) {
            throw new ExcelImportException(ExcelErrorCode.ZIP_UNSAFE_ENTRY);
        }
        String name = rawName.replace('\\', '/');
        if (name.startsWith("/") || name.matches("^[A-Za-z]:.*")) {
            throw new ExcelImportException(ExcelErrorCode.ZIP_UNSAFE_ENTRY);
        }
        String[] segments = name.split("/", -1);
        for (String segment : segments) {
            if (segment.equals("..")) {
                throw new ExcelImportException(ExcelErrorCode.ZIP_UNSAFE_ENTRY);
            }
        }
        String first = segments[0];
        if (!ALLOWED_ROOTS.contains(first)) {
            throw new ExcelImportException(ExcelErrorCode.ZIP_UNSAFE_ENTRY);
        }
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.endsWith("vbaproject.bin") || lower.contains("xl/macrosheets/") || lower.contains("xl/macro")) {
            throw new ExcelImportException(ExcelErrorCode.MACRO_NOT_ALLOWED);
        }
        if (lower.contains("xl/embeddings/") || lower.contains("xl/externallinks/")
                || lower.contains("xl/activex/") || lower.contains("xl/ctrlprops/")) {
            throw new ExcelImportException(ExcelErrorCode.ZIP_UNSAFE_ENTRY);
        }
        return name;
    }

    /**
     * 以 ASCII 大小写不敏感方式在一个读取块内扫描禁止的 XML 标记，跨块时用失配回退保持边界检测。
     *
     * @param buffer 读取缓冲区（只消费前 read 字节）
     * @param read 本块有效字节数
     * @param state 每个标记当前已匹配的字节数，跨块保留
     */
    private static void scanForbiddenMarkers(byte[] buffer, int read, int[] state) {
        for (int i = 0; i < read; i++) {
            byte raw = buffer[i];
            // 仅做 ASCII 折叠，XML 关键字均为 ASCII，不涉及区域或编码猜测
            byte b = raw >= 'a' && raw <= 'z' ? (byte) (raw - 32) : raw;
            for (int m = 0; m < XML_FORBIDDEN_MARKERS.length; m++) {
                byte[] marker = XML_FORBIDDEN_MARKERS[m];
                int matched = state[m];
                if (b == marker[matched]) {
                    matched++;
                    if (matched == marker.length) {
                        throw new ExcelImportException(ExcelErrorCode.UNSAFE_XML);
                    }
                    state[m] = matched;
                } else {
                    // 标记首字符均为 '<'，失配后当前字节若是 '<' 则从 1 重新开始，否则归零
                    state[m] = b == marker[0] ? 1 : 0;
                }
            }
        }
    }

    /**
     * 仅检查文件头是否像 ZIP 或 OLE2（旧版 xls/加密容器）以尽早区分格式问题。
     *
     * @param head 文件前若干字节
     * @throws ExcelImportException 不是 ZIP 时抛出
     */
    static void checkMagic(byte[] head) {
        if (head.length >= 4 && head[0] == 'P' && head[1] == 'K'
                && ((head[2] == 3 && head[3] == 4) || (head[2] == 5 && head[3] == 6) || (head[2] == 7 && head[3] == 8))) {
            return;
        }
        if (head.length >= 8 && (head[0] & 0xFF) == 0xD0 && (head[1] & 0xFF) == 0xCF
                && (head[2] & 0xFF) == 0x11 && (head[3] & 0xFF) == 0xE0) {
            // OLE2 复合文档可能是旧版 xls 或加密 OOXML；两者均不受首期支持
            throw new ExcelImportException(ExcelErrorCode.UNSUPPORTED_FORMAT);
        }
        throw new ExcelImportException(ExcelErrorCode.INVALID_FILE);
    }

    /**
     * 读取文件头供 {@link #checkMagic(byte[])} 判断。
     *
     * @param file 临时文件
     * @return 最多 8 字节的文件头
     * @throws IOException 读取失败
     */
    static byte[] readHead(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return in.readNBytes(8);
        }
    }

    /**
     * 对结构相关 XML 条目做 StAX 流式计数：只统计开始/结束标签与字符数，不构建 DOM 或文本对象。
     *
     * <p>该扫描器显式关闭 DTD 与外部实体；共享字符串/样式计数按条目统计，合并单元格按工作表重置，
     * 文本字符数跨条目累计。</p>
     */
    private static final class StructureScanner {

        /** 资源上限，决定四类结构计数的阈值。 */
        private final ExcelLimits limits;
        /** 超时/取消检查器。 */
        private final TaskGuard guard;
        /** 已扫描的共享字符串与内联字符串累计文本字符数。 */
        private long cumulativeTextLength;

        /**
         * @param limits 资源上限
         * @param guard 超时/取消检查器
         */
        StructureScanner(ExcelLimits limits, TaskGuard guard) {
            this.limits = limits;
            this.guard = guard;
        }

        /**
         * 若条目属于共享字符串、样式或工作表 XML，则流式扫描其结构计数并检查上限。
         *
         * @param zip 已打开的 ZIP
         * @param entry 当前条目
         * @param name 已校验的条目名
         * @throws ExcelImportException 结构计数超限或 XML 损坏时抛出
         */
        void scanIfStructural(ZipFile zip, ZipEntry entry, String name) {
            String lower = name.toLowerCase(Locale.ROOT);
            boolean sharedStrings = "xl/sharedstrings.xml".equals(lower);
            boolean styles = "xl/styles.xml".equals(lower);
            boolean worksheet = lower.startsWith("xl/worksheets/") && lower.endsWith(".xml");
            if (!sharedStrings && !styles && !worksheet) {
                return;
            }
            XMLInputFactory factory = XMLInputFactory.newFactory();
            try {
                // 纵深防御：即使字节级声明扫描未命中，也不允许结构扫描器解析 DTD、实体或访问外部资源
                factory.setProperty(XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
                factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
            } catch (IllegalArgumentException e) {
                throw new ExcelImportException(ExcelErrorCode.ENGINE_ERROR, e);
            }
            int sharedStringCount = 0;
            int styleCount = 0;
            int mergedCellCount = 0;
            int depth = 0;
            int textDepth = -1;
            boolean inCellXfs = false;
            XMLStreamReader reader = null;
            try (InputStream in = zip.getInputStream(entry)) {
                reader = factory.createXMLStreamReader(in, StandardCharsets.UTF_8.name());
                while (reader.hasNext()) {
                    guard.checkpoint();
                    int event = reader.next();
                    if (event == XMLStreamConstants.START_ELEMENT) {
                        depth++;
                        String local = reader.getLocalName();
                        if (sharedStrings) {
                            if ("si".equals(local)) {
                                sharedStringCount++;
                                if (sharedStringCount > limits.maxSharedStrings()) {
                                    throw new ExcelImportException(ExcelErrorCode.SHARED_STRINGS_LIMIT_EXCEEDED,
                                            limits.maxSharedStrings());
                                }
                            }
                            if ("t".equals(local) && textDepth < 0) {
                                textDepth = depth;
                            }
                        } else if (styles) {
                            if ("cellXfs".equals(local)) {
                                inCellXfs = true;
                            } else if (inCellXfs && "xf".equals(local)) {
                                styleCount++;
                                if (styleCount > limits.maxStyles()) {
                                    throw new ExcelImportException(ExcelErrorCode.STYLES_LIMIT_EXCEEDED,
                                            limits.maxStyles());
                                }
                            }
                        } else {
                            if ("mergeCell".equals(local)) {
                                mergedCellCount++;
                                if (mergedCellCount > limits.maxMergedCells()) {
                                    throw new ExcelImportException(ExcelErrorCode.MERGED_CELLS_LIMIT_EXCEEDED,
                                            limits.maxMergedCells());
                                }
                            }
                            if ("t".equals(local) && textDepth < 0) {
                                textDepth = depth;
                            }
                        }
                    } else if (event == XMLStreamConstants.CHARACTERS || event == XMLStreamConstants.CDATA
                            || event == XMLStreamConstants.SPACE) {
                        if (textDepth > 0) {
                            cumulativeTextLength += reader.getTextLength();
                            if (cumulativeTextLength > limits.maxCumulativeTextLength()) {
                                throw new ExcelImportException(ExcelErrorCode.CUMULATIVE_TEXT_LENGTH_EXCEEDED,
                                        limits.maxCumulativeTextLength());
                            }
                        }
                    } else if (event == XMLStreamConstants.END_ELEMENT) {
                        if (textDepth == depth) {
                            textDepth = -1;
                        }
                        if (styles && "cellXfs".equals(reader.getLocalName())) {
                            inCellXfs = false;
                        }
                        depth--;
                    }
                }
            } catch (ExcelImportException e) {
                throw e;
            } catch (XMLStreamException | IOException e) {
                throw new ExcelImportException(ExcelErrorCode.INVALID_FILE, e);
            } finally {
                if (reader != null) {
                    try {
                        reader.close();
                    } catch (XMLStreamException ignored) {
                        // 扫描已结束或异常退出，关闭失败不覆盖原始错误
                    }
                }
            }
        }
    }
}
