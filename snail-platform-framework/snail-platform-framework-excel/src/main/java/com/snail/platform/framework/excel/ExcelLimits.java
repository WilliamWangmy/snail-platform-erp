package com.snail.platform.framework.excel;

import java.time.Duration;
import java.util.Objects;

/**
 * 导入导出任务的资源与安全上限，所有字段不可变且有绝对值天花板。
 *
 * <p>业务可调低或适度调高限制，但不能通过选项突破 {@code ABSOLUTE_*} 常量，避免把安全基线绕开。
 * 超时与取消为协作式检查：在行、分页、流复制与预检的检查点生效。</p>
 */
public final class ExcelLimits {

    /** 输入字节数默认上限：64 MiB。 */
    public static final long DEFAULT_MAX_INPUT_BYTES = 64L * 1024 * 1024;
    /** 输出字节数默认上限：256 MiB。 */
    public static final long DEFAULT_MAX_OUTPUT_BYTES = 256L * 1024 * 1024;
    /** ZIP 条目数默认上限。 */
    public static final int DEFAULT_MAX_ZIP_ENTRIES = 512;
    /** 实际累计解压字节数默认上限：256 MiB。 */
    public static final long DEFAULT_MAX_UNCOMPRESSED_BYTES = 256L * 1024 * 1024;
    /** 累计压缩比默认上限（解压字节 / 输入字节）。 */
    public static final double DEFAULT_MAX_COMPRESSION_RATIO = 200.0;
    /** 工作表数量默认上限。 */
    public static final int DEFAULT_MAX_SHEETS = 32;
    /** 单表数据行数默认上限。 */
    public static final int DEFAULT_MAX_ROWS = 100_000;
    /** 列数默认上限。 */
    public static final int DEFAULT_MAX_COLUMNS = 256;
    /** 单个文本单元格字符数默认上限。 */
    public static final int DEFAULT_MAX_TEXT_LENGTH = 32_767;
    /** 单次任务默认耗时上限。 */
    public static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(60);
    /** 单个 ZIP 条目默认解压上限：128 MiB。 */
    public static final long DEFAULT_MAX_SINGLE_ENTRY_UNCOMPRESSED_BYTES = 128L * 1024 * 1024;
    /** 共享字符串表（xl/sharedStrings.xml）默认条目数上限。 */
    public static final int DEFAULT_MAX_SHARED_STRINGS = 1_000_000;
    /** 样式表（xl/styles.xml）中 cellXfs 的单元格格式默认数量上限。 */
    public static final int DEFAULT_MAX_STYLES = 4_096;
    /** 单个工作表默认合并单元格数量上限。 */
    public static final int DEFAULT_MAX_MERGED_CELLS = 100_000;
    /** 共享字符串与内联字符串默认累计文本字符数上限。 */
    public static final long DEFAULT_MAX_CUMULATIVE_TEXT_LENGTH = 16_000_000L;

    /** 输入字节数绝对上限：1 GiB。 */
    public static final long ABSOLUTE_MAX_INPUT_BYTES = 1024L * 1024 * 1024;
    /** 输出字节数绝对上限：2 GiB。 */
    public static final long ABSOLUTE_MAX_OUTPUT_BYTES = 2L * 1024 * 1024 * 1024;
    /** ZIP 条目数绝对上限。 */
    public static final int ABSOLUTE_MAX_ZIP_ENTRIES = 10_000;
    /** 累计解压字节数绝对上限：4 GiB。 */
    public static final long ABSOLUTE_MAX_UNCOMPRESSED_BYTES = 4L * 1024 * 1024 * 1024;
    /** 压缩比绝对上限。 */
    public static final double ABSOLUTE_MAX_COMPRESSION_RATIO = 10_000.0;
    /** 工作表数量绝对上限。 */
    public static final int ABSOLUTE_MAX_SHEETS = 1024;
    /** 单表行数绝对上限（xlsx 单表最大行数减表头）。 */
    public static final int ABSOLUTE_MAX_ROWS = 1_048_576;
    /** 列数绝对上限（xlsx 最大列数）。 */
    public static final int ABSOLUTE_MAX_COLUMNS = 16_384;
    /** 文本长度绝对上限（xlsx 单单元格最大字符数）。 */
    public static final int ABSOLUTE_MAX_TEXT_LENGTH = 32_767;
    /** 耗时绝对上限。 */
    public static final Duration ABSOLUTE_MAX_TIMEOUT = Duration.ofHours(24);
    /** 单个 ZIP 条目解压字节数绝对上限：2 GiB。 */
    public static final long ABSOLUTE_MAX_SINGLE_ENTRY_UNCOMPRESSED_BYTES = 2048L * 1024 * 1024;
    /** 共享字符串条目数绝对上限。 */
    public static final int ABSOLUTE_MAX_SHARED_STRINGS = 5_000_000;
    /** cellXfs 单元格格式数量绝对上限。 */
    public static final int ABSOLUTE_MAX_STYLES = 65_536;
    /** 单个工作表合并单元格数量绝对上限。 */
    public static final int ABSOLUTE_MAX_MERGED_CELLS = 1_000_000;
    /** 累计文本字符数绝对上限。 */
    public static final long ABSOLUTE_MAX_CUMULATIVE_TEXT_LENGTH = 64_000_000L;

    /** 输入字节数上限，超限时导入在复制阶段即拒绝。 */
    private final long maxInputBytes;
    /** 输出字节数上限，导出写入临时文件期间即计数拒绝。 */
    private final long maxOutputBytes;
    /** ZIP 中央目录条目数上限。 */
    private final int maxZipEntries;
    /** 实际累计解压字节数上限，不信任中央目录声明值。 */
    private final long maxUncompressedBytes;
    /** 累计解压字节数与输入字节数之比上限。 */
    private final double maxCompressionRatio;
    /** 工作簿工作表数量上限。 */
    private final int maxSheets;
    /** 单表数据行数上限（不含表头）。 */
    private final int maxRows;
    /** 列数上限。 */
    private final int maxColumns;
    /** 单个文本单元格长度上限。 */
    private final int maxTextLength;
    /** 单次任务耗时上限。 */
    private final Duration timeout;
    /** 单个 ZIP 条目实际解压字节数上限。 */
    private final long maxSingleEntryUncompressedBytes;
    /** 共享字符串条目数上限。 */
    private final int maxSharedStrings;
    /** cellXfs 单元格格式数量上限。 */
    private final int maxStyles;
    /** 单个工作表合并单元格数量上限。 */
    private final int maxMergedCells;
    /** 共享字符串与内联字符串累计文本字符数上限。 */
    private final long maxCumulativeTextLength;

    /**
     * 构造资源上限，所有字段在构造时做范围校验。
     *
     * @param maxInputBytes 输入字节数上限
     * @param maxOutputBytes 输出字节数上限
     * @param maxZipEntries ZIP 条目数上限
     * @param maxUncompressedBytes 累计解压字节数上限
     * @param maxCompressionRatio 累计压缩比上限
     * @param maxSheets 工作表数量上限
     * @param maxRows 单表数据行数上限
     * @param maxColumns 列数上限
     * @param maxTextLength 单个文本长度上限
     * @param timeout 任务耗时上限
     */
    public ExcelLimits(long maxInputBytes, long maxOutputBytes, int maxZipEntries, long maxUncompressedBytes,
                       double maxCompressionRatio, int maxSheets, int maxRows, int maxColumns, int maxTextLength,
                       Duration timeout) {
        this(maxInputBytes, maxOutputBytes, maxZipEntries, maxUncompressedBytes, maxCompressionRatio, maxSheets,
                maxRows, maxColumns, maxTextLength, timeout, DEFAULT_MAX_SINGLE_ENTRY_UNCOMPRESSED_BYTES,
                DEFAULT_MAX_SHARED_STRINGS, DEFAULT_MAX_STYLES, DEFAULT_MAX_MERGED_CELLS,
                DEFAULT_MAX_CUMULATIVE_TEXT_LENGTH);
    }

    /**
     * 构造含结构规模上限的资源限制，所有字段在构造时做范围校验。
     *
     * @param maxInputBytes 输入字节数上限
     * @param maxOutputBytes 输出字节数上限
     * @param maxZipEntries ZIP 条目数上限
     * @param maxUncompressedBytes 累计解压字节数上限
     * @param maxCompressionRatio 累计压缩比上限
     * @param maxSheets 工作表数量上限
     * @param maxRows 单表数据行数上限
     * @param maxColumns 列数上限
     * @param maxTextLength 单个文本长度上限
     * @param timeout 任务耗时上限
     * @param maxSingleEntryUncompressedBytes 单个 ZIP 条目实际解压字节数上限
     * @param maxSharedStrings 共享字符串条目数上限
     * @param maxStyles cellXfs 单元格格式数量上限
     * @param maxMergedCells 单个工作表合并单元格数量上限
     * @param maxCumulativeTextLength 共享字符串与内联字符串累计文本字符数上限
     */
    public ExcelLimits(long maxInputBytes, long maxOutputBytes, int maxZipEntries, long maxUncompressedBytes,
                       double maxCompressionRatio, int maxSheets, int maxRows, int maxColumns, int maxTextLength,
                       Duration timeout, long maxSingleEntryUncompressedBytes, int maxSharedStrings, int maxStyles,
                       int maxMergedCells, long maxCumulativeTextLength) {
        this.maxInputBytes = checkRange("maxInputBytes", maxInputBytes, ABSOLUTE_MAX_INPUT_BYTES);
        this.maxOutputBytes = checkRange("maxOutputBytes", maxOutputBytes, ABSOLUTE_MAX_OUTPUT_BYTES);
        this.maxZipEntries = checkIntRange("maxZipEntries", maxZipEntries, ABSOLUTE_MAX_ZIP_ENTRIES);
        this.maxUncompressedBytes = checkRange("maxUncompressedBytes", maxUncompressedBytes, ABSOLUTE_MAX_UNCOMPRESSED_BYTES);
        if (!Double.isFinite(maxCompressionRatio) || maxCompressionRatio <= 0 || maxCompressionRatio > ABSOLUTE_MAX_COMPRESSION_RATIO) {
            throw new IllegalArgumentException("maxCompressionRatio out of range: " + maxCompressionRatio);
        }
        this.maxCompressionRatio = maxCompressionRatio;
        this.maxSheets = checkIntRange("maxSheets", maxSheets, ABSOLUTE_MAX_SHEETS);
        this.maxRows = checkIntRange("maxRows", maxRows, ABSOLUTE_MAX_ROWS);
        this.maxColumns = checkIntRange("maxColumns", maxColumns, ABSOLUTE_MAX_COLUMNS);
        this.maxTextLength = checkIntRange("maxTextLength", maxTextLength, ABSOLUTE_MAX_TEXT_LENGTH);
        Objects.requireNonNull(timeout, "timeout must not be null");
        if (timeout.isZero() || timeout.isNegative() || timeout.compareTo(ABSOLUTE_MAX_TIMEOUT) > 0) {
            throw new IllegalArgumentException("timeout out of range: " + timeout);
        }
        this.timeout = timeout;
        this.maxSingleEntryUncompressedBytes = checkRange("maxSingleEntryUncompressedBytes",
                maxSingleEntryUncompressedBytes, ABSOLUTE_MAX_SINGLE_ENTRY_UNCOMPRESSED_BYTES);
        this.maxSharedStrings = checkIntRange("maxSharedStrings", maxSharedStrings, ABSOLUTE_MAX_SHARED_STRINGS);
        this.maxStyles = checkIntRange("maxStyles", maxStyles, ABSOLUTE_MAX_STYLES);
        this.maxMergedCells = checkIntRange("maxMergedCells", maxMergedCells, ABSOLUTE_MAX_MERGED_CELLS);
        this.maxCumulativeTextLength = checkRange("maxCumulativeTextLength", maxCumulativeTextLength,
                ABSOLUTE_MAX_CUMULATIVE_TEXT_LENGTH);
    }

    /**
     * 返回默认资源上限。
     *
     * @return 默认配置的新实例
     */
    public static ExcelLimits defaults() {
        return builder().build();
    }

    /**
     * 创建可调限制的构造器，初始值为默认上限。
     *
     * @return 新的构造器
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * 校验 long 型上限在 (0, absolute] 区间。
     *
     * @param name 字段名，用于配置异常提示
     * @param value 待校验值
     * @param absolute 绝对上限
     * @return 原值
     */
    private static long checkRange(String name, long value, long absolute) {
        if (value <= 0 || value > absolute) {
            throw new IllegalArgumentException(name + " out of range (1.." + absolute + "): " + value);
        }
        return value;
    }

    /**
     * 校验 int 型上限在 (0, absolute] 区间。
     *
     * @param name 字段名
     * @param value 待校验值
     * @param absolute 绝对上限
     * @return 原值
     */
    private static int checkIntRange(String name, int value, int absolute) {
        if (value <= 0 || value > absolute) {
            throw new IllegalArgumentException(name + " out of range (1.." + absolute + "): " + value);
        }
        return value;
    }

    /**
     * 输入字节数上限。
     *
     * @return 上限字节数
     */
    public long maxInputBytes() {
        return maxInputBytes;
    }

    /**
     * 输出字节数上限。
     *
     * @return 上限字节数
     */
    public long maxOutputBytes() {
        return maxOutputBytes;
    }

    /**
     * ZIP 条目数上限。
     *
     * @return 最大条目数
     */
    public int maxZipEntries() {
        return maxZipEntries;
    }

    /**
     * 累计解压字节数上限。
     *
     * @return 上限字节数
     */
    public long maxUncompressedBytes() {
        return maxUncompressedBytes;
    }

    /**
     * 累计压缩比上限。
     *
     * @return 最大解压字节/输入字节比
     */
    public double maxCompressionRatio() {
        return maxCompressionRatio;
    }

    /**
     * 工作表数量上限。
     *
     * @return 最大 Sheet 数
     */
    public int maxSheets() {
        return maxSheets;
    }

    /**
     * 单表数据行数上限。
     *
     * @return 最大数据行数
     */
    public int maxRows() {
        return maxRows;
    }

    /**
     * 列数上限。
     *
     * @return 最大列数
     */
    public int maxColumns() {
        return maxColumns;
    }

    /**
     * 单个文本单元格字符数上限。
     *
     * @return 最大字符数
     */
    public int maxTextLength() {
        return maxTextLength;
    }

    /**
     * 单次任务耗时上限。
     *
     * @return 耗时上限
     */
    public Duration timeout() {
        return timeout;
    }

    /**
     * 单个 ZIP 条目实际解压字节数上限。
     *
     * @return 上限字节数
     */
    public long maxSingleEntryUncompressedBytes() {
        return maxSingleEntryUncompressedBytes;
    }

    /**
     * 共享字符串条目数上限。
     *
     * @return 最大共享字符串条目数
     */
    public int maxSharedStrings() {
        return maxSharedStrings;
    }

    /**
     * cellXfs 单元格格式数量上限。
     *
     * @return 最大样式数量
     */
    public int maxStyles() {
        return maxStyles;
    }

    /**
     * 单个工作表合并单元格数量上限。
     *
     * @return 最大合并单元格数
     */
    public int maxMergedCells() {
        return maxMergedCells;
    }

    /**
     * 共享字符串与内联字符串累计文本字符数上限。
     *
     * @return 最大累计字符数
     */
    public long maxCumulativeTextLength() {
        return maxCumulativeTextLength;
    }

    /**
     * 资源上限的可变构造器，仅在 {@link #build()} 时生成不可变对象。
     */
    public static final class Builder {

        /** 输入字节数上限，默认 64 MiB。 */
        private long maxInputBytes = DEFAULT_MAX_INPUT_BYTES;
        /** 输出字节数上限，默认 256 MiB。 */
        private long maxOutputBytes = DEFAULT_MAX_OUTPUT_BYTES;
        /** ZIP 条目数上限，默认 512。 */
        private int maxZipEntries = DEFAULT_MAX_ZIP_ENTRIES;
        /** 累计解压字节数上限，默认 256 MiB。 */
        private long maxUncompressedBytes = DEFAULT_MAX_UNCOMPRESSED_BYTES;
        /** 累计压缩比上限，默认 200。 */
        private double maxCompressionRatio = DEFAULT_MAX_COMPRESSION_RATIO;
        /** 工作表数量上限，默认 32。 */
        private int maxSheets = DEFAULT_MAX_SHEETS;
        /** 单表数据行数上限，默认 100000。 */
        private int maxRows = DEFAULT_MAX_ROWS;
        /** 列数上限，默认 256。 */
        private int maxColumns = DEFAULT_MAX_COLUMNS;
        /** 单个文本长度上限，默认 32767。 */
        private int maxTextLength = DEFAULT_MAX_TEXT_LENGTH;
        /** 任务耗时上限，默认 60 秒。 */
        private Duration timeout = DEFAULT_TIMEOUT;
        /** 单个 ZIP 条目解压上限，默认 128 MiB。 */
        private long maxSingleEntryUncompressedBytes = DEFAULT_MAX_SINGLE_ENTRY_UNCOMPRESSED_BYTES;
        /** 共享字符串条目数上限，默认 1000000。 */
        private int maxSharedStrings = DEFAULT_MAX_SHARED_STRINGS;
        /** cellXfs 样式数量上限，默认 4096。 */
        private int maxStyles = DEFAULT_MAX_STYLES;
        /** 单个工作表合并单元格上限，默认 100000。 */
        private int maxMergedCells = DEFAULT_MAX_MERGED_CELLS;
        /** 累计文本字符数上限，默认 16000000。 */
        private long maxCumulativeTextLength = DEFAULT_MAX_CUMULATIVE_TEXT_LENGTH;

        /** 构造器只允许通过外部 {@link ExcelLimits#builder()} 创建。 */
        private Builder() {
        }

        /**
         * 设置输入字节数上限。
         *
         * @param value 上限字节数
         * @return 当前构造器
         */
        public Builder maxInputBytes(long value) {
            this.maxInputBytes = value;
            return this;
        }

        /**
         * 设置输出字节数上限。
         *
         * @param value 上限字节数
         * @return 当前构造器
         */
        public Builder maxOutputBytes(long value) {
            this.maxOutputBytes = value;
            return this;
        }

        /**
         * 设置 ZIP 条目数上限。
         *
         * @param value 最大条目数
         * @return 当前构造器
         */
        public Builder maxZipEntries(int value) {
            this.maxZipEntries = value;
            return this;
        }

        /**
         * 设置累计解压字节数上限。
         *
         * @param value 上限字节数
         * @return 当前构造器
         */
        public Builder maxUncompressedBytes(long value) {
            this.maxUncompressedBytes = value;
            return this;
        }

        /**
         * 设置累计压缩比上限。
         *
         * @param value 最大解压字节/输入字节比
         * @return 当前构造器
         */
        public Builder maxCompressionRatio(double value) {
            this.maxCompressionRatio = value;
            return this;
        }

        /**
         * 设置工作表数量上限。
         *
         * @param value 最大 Sheet 数
         * @return 当前构造器
         */
        public Builder maxSheets(int value) {
            this.maxSheets = value;
            return this;
        }

        /**
         * 设置单表数据行数上限。
         *
         * @param value 最大数据行数
         * @return 当前构造器
         */
        public Builder maxRows(int value) {
            this.maxRows = value;
            return this;
        }

        /**
         * 设置列数上限。
         *
         * @param value 最大列数
         * @return 当前构造器
         */
        public Builder maxColumns(int value) {
            this.maxColumns = value;
            return this;
        }

        /**
         * 设置单个文本长度上限。
         *
         * @param value 最大字符数
         * @return 当前构造器
         */
        public Builder maxTextLength(int value) {
            this.maxTextLength = value;
            return this;
        }

        /**
         * 设置任务耗时上限。
         *
         * @param value 耗时上限，必须为正且不超过 24 小时
         * @return 当前构造器
         */
        public Builder timeout(Duration value) {
            this.timeout = value;
            return this;
        }

        /**
         * 设置单个 ZIP 条目实际解压字节数上限。
         *
         * @param value 上限字节数，必须为正且不超过绝对上限
         * @return 当前构造器
         */
        public Builder maxSingleEntryUncompressedBytes(long value) {
            this.maxSingleEntryUncompressedBytes = value;
            return this;
        }

        /**
         * 设置共享字符串条目数上限。
         *
         * @param value 最大条目数，必须为正且不超过绝对上限
         * @return 当前构造器
         */
        public Builder maxSharedStrings(int value) {
            this.maxSharedStrings = value;
            return this;
        }

        /**
         * 设置 cellXfs 单元格格式数量上限。
         *
         * @param value 最大样式数，必须为正且不超过绝对上限
         * @return 当前构造器
         */
        public Builder maxStyles(int value) {
            this.maxStyles = value;
            return this;
        }

        /**
         * 设置单个工作表合并单元格数量上限。
         *
         * @param value 最大合并单元格数，必须为正且不超过绝对上限
         * @return 当前构造器
         */
        public Builder maxMergedCells(int value) {
            this.maxMergedCells = value;
            return this;
        }

        /**
         * 设置共享字符串与内联字符串累计文本字符数上限。
         *
         * @param value 最大累计字符数，必须为正且不超过绝对上限
         * @return 当前构造器
         */
        public Builder maxCumulativeTextLength(long value) {
            this.maxCumulativeTextLength = value;
            return this;
        }

        /**
         * 生成不可变资源上限并触发全量校验。
         *
         * @return 不可变资源上限
         */
        public ExcelLimits build() {
            return new ExcelLimits(maxInputBytes, maxOutputBytes, maxZipEntries, maxUncompressedBytes,
                    maxCompressionRatio, maxSheets, maxRows, maxColumns, maxTextLength, timeout,
                    maxSingleEntryUncompressedBytes, maxSharedStrings, maxStyles, maxMergedCells,
                    maxCumulativeTextLength);
        }
    }
}
