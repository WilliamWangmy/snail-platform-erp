package com.snail.platform.framework.excel;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 流式导入选项：声明列契约、目标 Sheet 与表头行、错误/公式策略、显式时区及资源限制。
 *
 * <p>所有声明列都必须在表头出现；{@link ExcelColumn#required()} 控制每个数据行值是否允许为空。
 * 默认不裁剪文本、默认不忽略未知列、默认只接受公式缓存结果且拒绝错误单元格。</p>
 */
public final class ImportOptions {

    /** 错误收集条数绝对上限，业务选项不可突破。 */
    public static final int ABSOLUTE_MAX_ERRORS = 10_000;
    /** 无自定义转换器时，默认转换器可处理的声明类型集合。 */
    private static final Set<Class<?>> SUPPORTED_DEFAULT_TYPES = Set.of(
            String.class, Object.class, BigDecimal.class, BigInteger.class, Byte.class, Short.class, Integer.class,
            Long.class, Float.class, Double.class, Boolean.class, LocalDate.class, LocalDateTime.class,
            LocalTime.class, Instant.class, OffsetDateTime.class, ZonedDateTime.class);

    /** 声明列契约，顺序即导入后业务值顺序。 */
    private final List<ExcelColumn<?>> columns;
    /** 目标 Sheet 索引（0 开始）；与 sheetName 互斥，均为 null 时读取第 0 个。 */
    private final Integer sheetIndex;
    /** 目标 Sheet 名称；与 sheetIndex 互斥。 */
    private final String sheetName;
    /** 表头所在 Excel 行号（1 开始，默认 1）。 */
    private final int headerRowNumber;
    /** 是否跳过所有单元格均为空的物理行。 */
    private final boolean ignoreEmptyRows;
    /** 未声明列的处理策略。 */
    private final UnknownColumnPolicy unknownColumnPolicy;
    /** 是否要求实际表头匹配顺序与声明顺序一致。 */
    private final boolean requireDeclarationOrder;
    /** 最多收集的错误条数；达到上限后继续扫描但丢弃明细并标记截断。 */
    private final int maxErrors;
    /** 公式单元格处理策略。 */
    private final FormulaCellPolicy formulaCellPolicy;
    /** 错误单元格处理策略。 */
    private final ErrorCellPolicy errorCellPolicy;
    /** 显式时区，仅提供给业务转换器与上下文，不使用 JVM 默认时区。 */
    private final ZoneId zoneId;
    /** 可选表头/枚举文本解析器。 */
    private final ExcelTextResolver textResolver;
    /** 资源上限。 */
    private final ExcelLimits limits;
    /** 协作式取消信号。 */
    private final CancellationToken cancellationToken;
    /** 受控临时目录；null 时使用 JVM 临时目录，临时文件在任务结束后删除。 */
    private final Path tempDirectory;

    /** 私有构造，仅由 Builder 创建。 */
    private ImportOptions(Builder builder) {
        this.columns = List.copyOf(builder.columns);
        this.sheetIndex = builder.sheetIndex;
        this.sheetName = builder.sheetName;
        this.headerRowNumber = builder.headerRowNumber;
        this.ignoreEmptyRows = builder.ignoreEmptyRows;
        this.unknownColumnPolicy = builder.unknownColumnPolicy;
        this.requireDeclarationOrder = builder.requireDeclarationOrder;
        this.maxErrors = builder.maxErrors;
        this.formulaCellPolicy = builder.formulaCellPolicy;
        this.errorCellPolicy = builder.errorCellPolicy;
        this.zoneId = builder.zoneId;
        this.textResolver = builder.textResolver;
        this.limits = builder.limits;
        this.cancellationToken = builder.cancellationToken;
        this.tempDirectory = builder.tempDirectory;
    }

    /**
     * 使用声明列创建导入选项构造器。
     *
     * @param columns 声明列，至少一列
     * @return 新的构造器
     */
    public static Builder builder(List<? extends ExcelColumn<?>> columns) {
        return new Builder(columns);
    }

    /**
     * 使用声明列可变参数创建导入选项构造器。
     *
     * @param columns 声明列，至少一列
     * @return 新的构造器
     */
    public static Builder builder(ExcelColumn<?>... columns) {
        return new Builder(List.of(columns));
    }

    /**
     * @return 不可变的声明列列表
     */
    public List<ExcelColumn<?>> columns() {
        return columns;
    }

    /**
     * @return 目标 Sheet 索引，可能为 null
     */
    public Integer sheetIndex() {
        return sheetIndex;
    }

    /**
     * @return 目标 Sheet 名称，可能为 null
     */
    public String sheetName() {
        return sheetName;
    }

    /**
     * @return 表头所在 Excel 行号（1 开始）
     */
    public int headerRowNumber() {
        return headerRowNumber;
    }

    /**
     * @return 是否跳过空行
     */
    public boolean ignoreEmptyRows() {
        return ignoreEmptyRows;
    }

    /**
     * @return 未知列策略
     */
    public UnknownColumnPolicy unknownColumnPolicy() {
        return unknownColumnPolicy;
    }

    /**
     * @return 是否严格校验表头列顺序
     */
    public boolean requireDeclarationOrder() {
        return requireDeclarationOrder;
    }

    /**
     * @return 最大错误收集条数
     */
    public int maxErrors() {
        return maxErrors;
    }

    /**
     * @return 公式单元格策略
     */
    public FormulaCellPolicy formulaCellPolicy() {
        return formulaCellPolicy;
    }

    /**
     * @return 错误单元格策略
     */
    public ErrorCellPolicy errorCellPolicy() {
        return errorCellPolicy;
    }

    /**
     * @return 显式时区
     */
    public ZoneId zoneId() {
        return zoneId;
    }

    /**
     * @return 可选文本解析器，可能为 null
     */
    public ExcelTextResolver textResolver() {
        return textResolver;
    }

    /**
     * @return 资源上限
     */
    public ExcelLimits limits() {
        return limits;
    }

    /**
     * @return 协作式取消信号
     */
    public CancellationToken cancellationToken() {
        return cancellationToken;
    }

    /**
     * @return 受控临时目录，可能为 null
     */
    public Path tempDirectory() {
        return tempDirectory;
    }

    /**
     * 导入选项构造器，build 时校验列定义与选项组合。
     */
    public static final class Builder {

        /** 声明列。 */
        private final List<ExcelColumn<?>> columns;
        /** 目标 Sheet 索引。 */
        private Integer sheetIndex;
        /** 目标 Sheet 名称。 */
        private String sheetName;
        /** 表头 Excel 行号，默认 1。 */
        private int headerRowNumber = 1;
        /** 是否跳过空行，默认 true。 */
        private boolean ignoreEmptyRows = true;
        /** 未知列策略，默认 FAIL。 */
        private UnknownColumnPolicy unknownColumnPolicy = UnknownColumnPolicy.FAIL;
        /** 是否严格校验表头列顺序，默认 false。 */
        private boolean requireDeclarationOrder;
        /** 最大错误收集条数，默认 100。 */
        private int maxErrors = 100;
        /** 公式策略，默认只接受缓存结果。 */
        private FormulaCellPolicy formulaCellPolicy = FormulaCellPolicy.CACHED_VALUE;
        /** 错误单元格策略，默认拒绝。 */
        private ErrorCellPolicy errorCellPolicy = ErrorCellPolicy.REJECT;
        /** 显式时区，默认 UTC（仅作上下文，不猜测数值日期时区）。 */
        private ZoneId zoneId = ZoneOffset.UTC;
        /** 可选文本解析器。 */
        private ExcelTextResolver textResolver;
        /** 资源上限，默认 ExcelLimits.defaults()。 */
        private ExcelLimits limits = ExcelLimits.defaults();
        /** 取消信号，默认永不取消。 */
        private CancellationToken cancellationToken = CancellationToken.never();
        /** 受控临时目录。 */
        private Path tempDirectory;

        /**
         * 构造器仅由 {@link ImportOptions#builder(List)} 创建。
         *
         * @param columns 声明列
         */
        private Builder(List<? extends ExcelColumn<?>> columns) {
            this.columns = new ArrayList<>();
            if (columns != null) {
                this.columns.addAll(columns);
            }
            // 由 build 统一给出可读错误，不在此处吞掉非法 null 元素
        }

        /**
         * 设置目标 Sheet 索引（0 开始），与 sheetName 互斥。
         *
         * @param value Sheet 索引
         * @return 当前构造器
         */
        public Builder sheetIndex(Integer value) {
            this.sheetIndex = value;
            return this;
        }

        /**
         * 设置目标 Sheet 名称，与 sheetIndex 互斥。
         *
         * @param value Sheet 名称
         * @return 当前构造器
         */
        public Builder sheetName(String value) {
            this.sheetName = value;
            return this;
        }

        /**
         * 设置表头所在 Excel 行号（1 开始）。
         *
         * @param value 表头行号
         * @return 当前构造器
         */
        public Builder headerRowNumber(int value) {
            this.headerRowNumber = value;
            return this;
        }

        /**
         * 设置是否跳过空行。
         *
         * @param value 是否跳过
         * @return 当前构造器
         */
        public Builder ignoreEmptyRows(boolean value) {
            this.ignoreEmptyRows = value;
            return this;
        }

        /**
         * 设置未知列策略。
         *
         * @param value 未知列策略
         * @return 当前构造器
         */
        public Builder unknownColumnPolicy(UnknownColumnPolicy value) {
            this.unknownColumnPolicy = value;
            return this;
        }

        /**
         * 设置是否要求实际表头列顺序与声明顺序一致。
         *
         * @param value 是否严格校验顺序
         * @return 当前构造器
         */
        public Builder requireDeclarationOrder(boolean value) {
            this.requireDeclarationOrder = value;
            return this;
        }

        /**
         * 设置最大错误收集条数（0..10000），0 表示不收集明细但继续统计失败行并标记截断。
         *
         * @param value 最大错误条数
         * @return 当前构造器
         */
        public Builder maxErrors(int value) {
            this.maxErrors = value;
            return this;
        }

        /**
         * 设置公式单元格策略。
         *
         * @param value 公式策略
         * @return 当前构造器
         */
        public Builder formulaCellPolicy(FormulaCellPolicy value) {
            this.formulaCellPolicy = value;
            return this;
        }

        /**
         * 设置错误单元格策略。
         *
         * @param value 错误单元格策略
         * @return 当前构造器
         */
        public Builder errorCellPolicy(ErrorCellPolicy value) {
            this.errorCellPolicy = value;
            return this;
        }

        /**
         * 设置显式时区，供业务转换器使用；默认 UTC。
         *
         * @param value 时区
         * @return 当前构造器
         */
        public Builder zoneId(ZoneId value) {
            this.zoneId = value;
            return this;
        }

        /**
         * 设置可选表头/枚举文本解析器。
         *
         * @param value 文本解析器
         * @return 当前构造器
         */
        public Builder textResolver(ExcelTextResolver value) {
            this.textResolver = value;
            return this;
        }

        /**
         * 设置资源上限。
         *
         * @param value 资源上限
         * @return 当前构造器
         */
        public Builder limits(ExcelLimits value) {
            this.limits = value;
            return this;
        }

        /**
         * 设置协作式取消信号。
         *
         * @param value 取消信号
         * @return 当前构造器
         */
        public Builder cancellationToken(CancellationToken value) {
            this.cancellationToken = value;
            return this;
        }

        /**
         * 设置受控临时目录；目录须已存在且可写，临时文件用后即删。
         *
         * @param value 临时目录
         * @return 当前构造器
         */
        public Builder tempDirectory(Path value) {
            this.tempDirectory = value;
            return this;
        }

        /**
         * 校验并生成不可变导入选项。
         *
         * @return 导入选项
         * @throws IllegalArgumentException 列定义为空/重复/类型不支持或选项组合非法时抛出
         */
        public ImportOptions build() {
            Objects.requireNonNull(limits, "limits must not be null");
            Objects.requireNonNull(unknownColumnPolicy, "unknownColumnPolicy must not be null");
            Objects.requireNonNull(formulaCellPolicy, "formulaCellPolicy must not be null");
            Objects.requireNonNull(errorCellPolicy, "errorCellPolicy must not be null");
            Objects.requireNonNull(zoneId, "zoneId must not be null");
            Objects.requireNonNull(cancellationToken, "cancellationToken must not be null");
            if (columns.isEmpty()) {
                throw new IllegalArgumentException("columns must not be empty");
            }
            if (columns.size() > limits.maxColumns()) {
                throw new IllegalArgumentException("column count exceeds limits.maxColumns: " + limits.maxColumns());
            }
            Set<String> ids = new HashSet<>();
            // 显式列索引在配置期就要求互不重复且落在全局列上限内，把结构冲突提前为确定性的参数错误
            Set<Integer> explicitColumnIndexes = new HashSet<>();
            for (ExcelColumn<?> column : columns) {
                Objects.requireNonNull(column, "column must not be null");
                if (!ids.add(column.id())) {
                    throw new IllegalArgumentException("duplicate column id: " + column.id());
                }
                if (column.columnIndex() != null) {
                    if (column.columnIndex() >= limits.maxColumns()) {
                        throw new IllegalArgumentException("column columnIndex exceeds limits.maxColumns: "
                                + column.columnIndex());
                    }
                    if (!explicitColumnIndexes.add(column.columnIndex())) {
                        throw new IllegalArgumentException("duplicate column columnIndex: " + column.columnIndex());
                    }
                }
                if (column.converter() == null && column.enumMapping() == null
                        && !SUPPORTED_DEFAULT_TYPES.contains(column.valueType())) {
                    throw new IllegalArgumentException("unsupported column valueType without converter: "
                            + column.valueType().getName());
                }
            }
            if (sheetIndex != null && sheetName != null) {
                throw new IllegalArgumentException("sheetIndex and sheetName are mutually exclusive");
            }
            if (sheetIndex != null && sheetIndex < 0) {
                throw new IllegalArgumentException("sheetIndex must not be negative");
            }
            if (sheetName != null && sheetName.isBlank()) {
                throw new IllegalArgumentException("sheetName must not be blank");
            }
            if (headerRowNumber < 1 || headerRowNumber > 1_048_576) {
                throw new IllegalArgumentException("headerRowNumber out of range: " + headerRowNumber);
            }
            if (maxErrors < 0 || maxErrors > ABSOLUTE_MAX_ERRORS) {
                throw new IllegalArgumentException("maxErrors out of range (0.." + ABSOLUTE_MAX_ERRORS + "): " + maxErrors);
            }
            return new ImportOptions(this);
        }
    }
}
