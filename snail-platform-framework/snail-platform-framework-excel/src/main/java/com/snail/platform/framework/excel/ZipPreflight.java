package com.snail.platform.framework.excel;

import java.io.IOException;
import java.io.FilterInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PushbackInputStream;
import java.io.Reader;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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
    /** 按解码后字符匹配的禁止 XML 标记，覆盖 UTF-16 等非 ASCII 兼容编码。 */
    private static final char[][] XML_FORBIDDEN_MARKERS = {"<!DOCTYPE".toCharArray(), "<!ENTITY".toCharArray()};
    /** 预检读取缓冲区大小。 */
    private static final int BUFFER_SIZE = 8192;
    /** 探测 XML 声明的字节前缀上限。 */
    private static final int XML_PROBE_SIZE = 1024;
    /** XML 声明中的 encoding 属性。 */
    private static final Pattern XML_ENCODING_DECL =
            Pattern.compile("^\\s*<\\?xml[^>]*encoding\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    /** 显式 UTF-32 字符集，用于识别无 BOM 或带 BOM 的 XML。 */
    private static final Charset UTF_32LE = Charset.forName("UTF-32LE");
    /** 显式 UTF-32 字符集，用于识别无 BOM 或带 BOM 的 XML。 */
    private static final Charset UTF_32BE = Charset.forName("UTF-32BE");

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
            long denominator = Math.max(1L, inputBytes);
            UncompressedBudget budget = new UncompressedBudget();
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
                String lowerName = name.toLowerCase(Locale.ROOT);
                boolean scanXml = lowerName.endsWith(".xml") || lowerName.endsWith(".rels");
                try (InputStream in = new EntryInputStream(zip.getInputStream(entry), limits, guard,
                        denominator, budget)) {
                    if (scanXml) {
                        scanXmlEntry(in);
                    } else {
                        byte[] buffer = new byte[BUFFER_SIZE];
                        while (in.read(buffer) != -1) {
                            // 非 XML 条目只做有界读取计数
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
            if (segment.equals("..") || segment.equals(".") || segment.isEmpty()) {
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
     * 读取 XML 条目字节并识别实际字符集，按解码后的字符流扫描禁止标记，避免 UTF-16 等编码绕过。
     *
     * @param raw 原始条目输入流
     * @throws IOException 读取或字符解码失败
     */
    private static void scanXmlEntry(InputStream raw) throws IOException {
        PushbackInputStream in = new PushbackInputStream(raw, XML_PROBE_SIZE);
        Charset charset = detectXmlCharset(in);
        CharsetDecoder decoder = charset.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);
        try (Reader reader = new InputStreamReader(in, decoder)) {
            int[] markerState = new int[XML_FORBIDDEN_MARKERS.length];
            char[] buffer = new char[BUFFER_SIZE];
            int read;
            while ((read = reader.read(buffer)) != -1) {
                scanForbiddenMarkers(buffer, read, markerState);
            }
        }
    }

    /**
     * 依据 BOM、XML 起始字节模式与 XML 声明确定字符集，并拒绝 EBCDIC/UTF-7 及编码声明冲突。
     *
     * @param in 支持回退的条目流
     * @return 用于完整条目解码的字符集
     * @throws IOException 读取探测字节失败
     */
    private static Charset detectXmlCharset(PushbackInputStream in) throws IOException {
        byte[] probe = new byte[XML_PROBE_SIZE];
        int length = 0;
        while (length < probe.length) {
            int read = in.read(probe, length, probe.length - length);
            if (read == -1) {
                break;
            }
            length += read;
        }
        if (length > 0) {
            in.unread(probe, 0, length);
        }
        if (isEbcdicXml(probe, length) || isUtf7Xml(probe, length)) {
            throw new ExcelImportException(ExcelErrorCode.INVALID_FILE);
        }
        Charset charset = null;
        int bomLength = 0;
        if (startsWith(probe, length, 0xEF, 0xBB, 0xBF)) {
            charset = StandardCharsets.UTF_8;
            bomLength = 3;
        } else if (startsWith(probe, length, 0x00, 0x00, 0xFE, 0xFF)) {
            charset = UTF_32BE;
            bomLength = 4;
        } else if (startsWith(probe, length, 0xFF, 0xFE, 0x00, 0x00)) {
            charset = UTF_32LE;
            bomLength = 4;
        } else if (startsWith(probe, length, 0xFE, 0xFF)) {
            charset = StandardCharsets.UTF_16BE;
            bomLength = 2;
        } else if (startsWith(probe, length, 0xFF, 0xFE)) {
            charset = StandardCharsets.UTF_16LE;
            bomLength = 2;
        } else if (startsWith(probe, length, 0x00, 0x00, 0x00, 0x3C)) {
            charset = UTF_32BE;
        } else if (startsWith(probe, length, 0x3C, 0x00, 0x00, 0x00)) {
            charset = UTF_32LE;
        } else if (startsWith(probe, length, 0x00, 0x3C, 0x00, 0x3F)) {
            charset = StandardCharsets.UTF_16BE;
        } else if (startsWith(probe, length, 0x3C, 0x00, 0x3F, 0x00)) {
            charset = StandardCharsets.UTF_16LE;
        } else if (startsWith(probe, length, 0x00, 0x3C)) {
            // 无 BOM 且无 XML 声明时也按下一位空字节识别 UTF-16 起始的 '<'
            charset = StandardCharsets.UTF_16BE;
        } else if (startsWith(probe, length, 0x3C, 0x00)) {
            charset = StandardCharsets.UTF_16LE;
        }
        boolean bytesIndicated = charset != null;
        if (charset == null) {
            charset = StandardCharsets.UTF_8;
        }
        String declaration = length > bomLength
                ? new String(probe, bomLength, length - bomLength, charset) : "";
        Matcher matcher = XML_ENCODING_DECL.matcher(declaration);
        if (matcher.find()) {
            String declaredName = matcher.group(1).trim();
            Charset declared;
            try {
                declared = Charset.forName(declaredName);
            } catch (IllegalArgumentException e) {
                throw new ExcelImportException(ExcelErrorCode.INVALID_FILE, e);
            }
            String canonical = declared.name().toUpperCase(Locale.ROOT);
            if (bytesIndicated) {
                // BOM/字节模式识别出的具体字节序优先，声明必须属于同一编码族
                if (!sameEncodingFamily(charset, canonical)) {
                    throw new ExcelImportException(ExcelErrorCode.INVALID_FILE);
                }
            } else {
                // 无 BOM/字节模式的流按声明解码；声明 UTF-16/32 与实际 ASCII 起始字节冲突，拒绝
                if (canonical.startsWith("UTF-16") || canonical.startsWith("UTF-32")) {
                    throw new ExcelImportException(ExcelErrorCode.INVALID_FILE);
                }
                charset = declared;
            }
        }
        return charset;
    }

    /**
     * 判断探测字节是否属于指定前缀。
     *
     * @param data 探测缓冲区
     * @param length 有效字节数
     * @param prefix 期望的无符号字节前缀
     * @return 是否匹配
     */
    private static boolean startsWith(byte[] data, int length, int... prefix) {
        if (length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if ((data[i] & 0xFF) != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    /**
     * 判断是否以 EBCDIC 编码的 XML 声明开头；解析器可能自动识别该编码，预检必须拒绝。
     *
     * @param data 探测缓冲区
     * @param length 有效字节数
     * @return 是否为 EBCDIC XML
     */
    private static boolean isEbcdicXml(byte[] data, int length) {
        return startsWith(data, length, 0x4C, 0x6F, 0xA7, 0x94);
    }

    /**
     * 判断是否带 UTF-7 BOM；弱编码可能导致关键字扫描失效，直接拒绝。
     *
     * @param data 探测缓冲区
     * @param length 有效字节数
     * @return 是否为 UTF-7 XML
     */
    private static boolean isUtf7Xml(byte[] data, int length) {
        if (length < 4 || !startsWith(data, length, 0x2B, 0x2F, 0x76)) {
            return false;
        }
        int fourth = data[3] & 0xFF;
        return fourth == 0x38 || fourth == 0x39 || fourth == 0x2B || fourth == 0x2F;
    }

    /**
     * 判断声明编码与 BOM/起始字节识别出的具体编码是否属于同一族。
     *
     * @param detected BOM/字节模式识别出的编码
     * @param declared 规范化后的声明编码（大写）
     * @return 是否兼容
     */
    private static boolean sameEncodingFamily(Charset detected, String declared) {
        String detectedName = detected.name().toUpperCase(Locale.ROOT);
        if ("UTF-16".equals(declared)) {
            return detectedName.startsWith("UTF-16");
        }
        if ("UTF-32".equals(declared)) {
            return detectedName.startsWith("UTF-32");
        }
        return detectedName.equals(declared);
    }

    /**
     * 以 ASCII 大小写不敏感方式在一个读取块内扫描禁止的 XML 标记，跨块时用失配回退保持边界检测。
     *
     * @param buffer 读取缓冲区（只消费前 read 字符）
     * @param read 本块有效字符数
     * @param state 每个标记当前已匹配的字符数，跨块保留
     */
    private static void scanForbiddenMarkers(char[] buffer, int read, int[] state) {
        for (int i = 0; i < read; i++) {
            char raw = buffer[i];
            // 仅做 ASCII 折叠，XML 关键字均为 ASCII；非 ASCII 字符不参与关键字匹配
            char c = raw >= 'a' && raw <= 'z' ? (char) (raw - 32) : raw;
            for (int m = 0; m < XML_FORBIDDEN_MARKERS.length; m++) {
                char[] marker = XML_FORBIDDEN_MARKERS[m];
                int matched = state[m];
                if (c == marker[matched]) {
                    matched++;
                    if (matched == marker.length) {
                        throw new ExcelImportException(ExcelErrorCode.UNSAFE_XML);
                    }
                    state[m] = matched;
                } else {
                    // 标记首字符均为 '<'，失配后当前字节若是 '<' 则从 1 重新开始，否则归零
                    state[m] = c == marker[0] ? 1 : 0;
                }
            }
        }
    }

    /**
     * 创建禁用 DTD 与外部实体的 StAX 工厂，供预检与 workbook 日期系统读取共用。
     *
     * @return 安全的 XMLInputFactory
     */
    static XMLInputFactory newXmlInputFactory() {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        try {
            // 纵深防御：即使字符扫描未命中，也不允许解析 DTD、实体或访问外部资源
            factory.setProperty(XMLInputFactory.SUPPORT_DTD, Boolean.FALSE);
            factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
        } catch (IllegalArgumentException e) {
            throw new ExcelImportException(ExcelErrorCode.ENGINE_ERROR, e);
        }
        return factory;
    }

    /**
     * 解压总量共享计数对象。
     */
    private static final class UncompressedBudget {
        /** 已实际读取的全部条目解压字节数。 */
        private long total;
    }

    /**
     * 逐块读取并实时校验单条目/总量/压缩比的有界流；读取异常时抛出导入错误。
     */
    private static final class EntryInputStream extends FilterInputStream {
        /** 资源上限。 */
        private final ExcelLimits limits;
        /** 超时/取消检查器。 */
        private final TaskGuard guard;
        /** 用于压缩比计算的输入字节数分母。 */
        private final long denominator;
        /** 跨条目累计解压总量。 */
        private final UncompressedBudget budget;
        /** 当前条目已读取字节数。 */
        private long entryUncompressed;

        /**
         * @param in 原始条目流
         * @param limits 资源上限
         * @param guard 超时/取消检查器
         * @param denominator 输入字节数分母
         * @param budget 累计解压总量
         */
        EntryInputStream(InputStream in, ExcelLimits limits, TaskGuard guard,
                         long denominator, UncompressedBudget budget) {
            super(in);
            this.limits = limits;
            this.guard = guard;
            this.denominator = denominator;
            this.budget = budget;
        }

        @Override
        public int read() throws IOException {
            int b = super.read();
            if (b != -1) {
                account(1);
            }
            return b;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int read = super.read(buffer, offset, length);
            if (read > 0) {
                account(read);
            }
            return read;
        }

        /**
         * 记录实际读取字节数并立即执行三类资源检查。
         *
         * @param bytes 本块实际读取字节数
         */
        private void account(int bytes) {
            guard.checkpoint();
            entryUncompressed += bytes;
            if (entryUncompressed > limits.maxSingleEntryUncompressedBytes()) {
                throw new ExcelImportException(ExcelErrorCode.ZIP_ENTRY_UNCOMPRESSED_SIZE_EXCEEDED,
                        limits.maxSingleEntryUncompressedBytes());
            }
            budget.total += bytes;
            if (budget.total > limits.maxUncompressedBytes()) {
                throw new ExcelImportException(ExcelErrorCode.ZIP_UNCOMPRESSED_SIZE_EXCEEDED,
                        limits.maxUncompressedBytes());
            }
            if ((double) budget.total / denominator > limits.maxCompressionRatio()) {
                throw new ExcelImportException(ExcelErrorCode.ZIP_COMPRESSION_RATIO_EXCEEDED,
                        limits.maxCompressionRatio());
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
            XMLInputFactory factory = newXmlInputFactory();
            int sharedStringCount = 0;
            int styleCount = 0;
            int mergedCellCount = 0;
            int depth = 0;
            int textDepth = -1;
            boolean inCellXfs = false;
            XMLStreamReader reader = null;
            try (InputStream in = zip.getInputStream(entry)) {
                // 不指定编码，由 StAX 按 BOM/XML 声明自动识别 UTF-8、UTF-16 等合法 OOXML 编码
                reader = factory.createXMLStreamReader(in);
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
