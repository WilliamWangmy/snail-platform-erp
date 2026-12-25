package com.snail.platform.framework.excel;

import java.nio.file.Path;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 导出选项：待写 Sheet 列表、公式注入策略、显式时区、取消信号、资源上限与临时目录。
 *
 * <p>默认不信任任何字符串单元格，按 {@link FormulaInjectionPolicy#ESCAPE} 将可能被公式引擎解释的文本
 * 安全文本化；默认时区 UTC 仅用于需要时区上下文的业务值，不改变用户传入的具体日期时间值。</p>
 */
public final class ExportOptions {

    /** 按顺序写出的 Sheet 列表。 */
    private final List<ExportSheet<?>> sheets;
    /** 字符串公式注入防护策略。 */
    private final FormulaInjectionPolicy formulaInjectionPolicy;
    /** 显式时区上下文。 */
    private final ZoneId zoneId;
    /** 协作式取消信号。 */
    private final CancellationToken cancellationToken;
    /** 资源上限。 */
    private final ExcelLimits limits;
    /** 受控临时目录；null 时使用 JVM 临时目录，临时文件在任务结束后删除。 */
    private final Path tempDirectory;
    /** 可选表头/枚举显示名的本地化解析器，null 时使用字面值。 */
    private final ExcelTextResolver textResolver;

    /** 私有构造，仅由 Builder 创建。 */
    private ExportOptions(Builder builder) {
        this.sheets = List.copyOf(builder.sheets);
        this.formulaInjectionPolicy = builder.formulaInjectionPolicy;
        this.zoneId = builder.zoneId;
        this.cancellationToken = builder.cancellationToken;
        this.limits = builder.limits;
        this.tempDirectory = builder.tempDirectory;
        this.textResolver = builder.textResolver;
    }

    /**
     * 创建导出选项构造器。
     *
     * @param sheets 待写 Sheet，至少一个
     * @return 新的构造器
     */
    public static Builder builder(List<ExportSheet<?>> sheets) {
        return new Builder(sheets);
    }

    /**
     * 创建导出选项构造器（可变参数）。
     *
     * @param sheets 待写 Sheet，至少一个
     * @return 新的构造器
     */
    public static Builder builder(ExportSheet<?>... sheets) {
        return new Builder(List.of(sheets));
    }

    /**
     * @return 不可变的 Sheet 列表
     */
    public List<ExportSheet<?>> sheets() {
        return sheets;
    }

    /**
     * @return 公式注入防护策略
     */
    public FormulaInjectionPolicy formulaInjectionPolicy() {
        return formulaInjectionPolicy;
    }

    /**
     * @return 显式时区上下文
     */
    public ZoneId zoneId() {
        return zoneId;
    }

    /**
     * @return 协作式取消信号
     */
    public CancellationToken cancellationToken() {
        return cancellationToken;
    }

    /**
     * @return 资源上限
     */
    public ExcelLimits limits() {
        return limits;
    }

    /**
     * @return 受控临时目录，可能为 null
     */
    public Path tempDirectory() {
        return tempDirectory;
    }

    /**
     * @return 可选文本解析器，可能为 null
     */
    public ExcelTextResolver textResolver() {
        return textResolver;
    }

    /**
     * 导出选项构造器，build 时校验 Sheet 与选项组合。
     */
    public static final class Builder {

        /** 待写 Sheet。 */
        private final List<ExportSheet<?>> sheets = new ArrayList<>();
        /** 公式防护策略，默认安全文本化。 */
        private FormulaInjectionPolicy formulaInjectionPolicy = FormulaInjectionPolicy.ESCAPE;
        /** 显式时区上下文，默认 UTC。 */
        private ZoneId zoneId = ZoneOffset.UTC;
        /** 取消信号，默认永不取消。 */
        private CancellationToken cancellationToken = CancellationToken.never();
        /** 资源上限，默认 ExcelLimits.defaults()。 */
        private ExcelLimits limits = ExcelLimits.defaults();
        /** 受控临时目录。 */
        private Path tempDirectory;
        /** 可选文本解析器。 */
        private ExcelTextResolver textResolver;

        /**
         * 构造器仅由 {@link ExportOptions#builder(List)} 创建。
         *
         * @param sheets 待写 Sheet
         */
        private Builder(List<ExportSheet<?>> sheets) {
            if (sheets != null) {
                this.sheets.addAll(sheets);
            }
        }

        /**
         * 设置公式注入防护策略。
         *
         * @param value 防护策略
         * @return 当前构造器
         */
        public Builder formulaInjectionPolicy(FormulaInjectionPolicy value) {
            this.formulaInjectionPolicy = value;
            return this;
        }

        /**
         * 设置显式时区上下文。
         *
         * @param value 时区
         * @return 当前构造器
         */
        public Builder zoneId(ZoneId value) {
            this.zoneId = value;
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
         * 设置可选表头/枚举显示名解析器（例如 framework-i18n 适配器）。
         *
         * @param value 文本解析器
         * @return 当前构造器
         */
        public Builder textResolver(ExcelTextResolver value) {
            this.textResolver = value;
            return this;
        }

        /**
         * 校验并生成不可变导出选项。
         *
         * @return 导出选项
         * @throws IllegalArgumentException Sheet/列为空、名称非法或超出资源上限时抛出
         */
        public ExportOptions build() {
            Objects.requireNonNull(formulaInjectionPolicy, "formulaInjectionPolicy must not be null");
            Objects.requireNonNull(zoneId, "zoneId must not be null");
            Objects.requireNonNull(cancellationToken, "cancellationToken must not be null");
            Objects.requireNonNull(limits, "limits must not be null");
            if (sheets.isEmpty()) {
                throw new IllegalArgumentException("sheets must not be empty");
            }
            if (sheets.size() > limits.maxSheets()) {
                throw new IllegalArgumentException("sheet count exceeds limits.maxSheets: " + limits.maxSheets());
            }
            Set<String> names = new HashSet<>();
            for (ExportSheet<?> sheet : sheets) {
                Objects.requireNonNull(sheet, "sheet must not be null");
                if (!names.add(sheet.sheetName())) {
                    throw new IllegalArgumentException("duplicate sheet name: " + sheet.sheetName());
                }
                if (sheet.columns().size() > limits.maxColumns()) {
                    throw new IllegalArgumentException("column count exceeds limits.maxColumns: " + limits.maxColumns());
                }
            }
            return new ExportOptions(this);
        }
    }
}
