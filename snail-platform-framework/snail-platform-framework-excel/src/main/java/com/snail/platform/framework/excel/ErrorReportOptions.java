package com.snail.platform.framework.excel;

import java.nio.file.Path;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Objects;

/**
 * 导入错误报告导出选项：只控制报告自身的注入防护、时区、资源上限、取消与临时目录。
 *
 * <p>报告不是新的导出模型，底层复用 {@link ExcelExporter}；因此这里的限制与安全策略和普通导出完全等价，
 * 不需要也无法绕过。不可变对象，由 {@link #builder()} 构造，默认值适用于一般管理后台导出。</p>
 */
public final class ErrorReportOptions {

    /** 默认选项实例：转义公式危险前缀、UTC 时区、默认资源上限、不可取消、系统临时目录。 */
    private static final ErrorReportOptions DEFAULTS = builder().build();

    /** 字符串注入防护策略。 */
    private final FormulaInjectionPolicy formulaInjectionPolicy;
    /** 瞬时日期类型的显式输出时区。 */
    private final ZoneId zoneId;
    /** 超时/取消检查器。 */
    private final CancellationToken cancellationToken;
    /** 资源上限（含错误报告的数据行上限与输出大小上限）。 */
    private final ExcelLimits limits;
    /** 可选临时目录，null 表示使用引擎默认临时目录。 */
    private final Path tempDirectory;

    /** 私有构造，仅由 Builder 创建。 */
    private ErrorReportOptions(Builder builder) {
        this.formulaInjectionPolicy = builder.formulaInjectionPolicy;
        this.zoneId = builder.zoneId;
        this.cancellationToken = builder.cancellationToken;
        this.limits = builder.limits;
        this.tempDirectory = builder.tempDirectory;
    }

    /**
     * @return 默认选项实例
     */
    public static ErrorReportOptions defaults() {
        return DEFAULTS;
    }

    /**
     * 创建错误报告导出选项构造器。
     *
     * @return 新的构造器
     */
    public static Builder builder() {
        return new Builder();
    }

    /**
     * @return 字符串注入防护策略
     */
    public FormulaInjectionPolicy formulaInjectionPolicy() {
        return formulaInjectionPolicy;
    }

    /**
     * @return 瞬时日期类型的显式输出时区
     */
    public ZoneId zoneId() {
        return zoneId;
    }

    /**
     * @return 超时/取消检查器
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
     * @return 可选临时目录，null 表示使用默认临时目录
     */
    public Path tempDirectory() {
        return tempDirectory;
    }

    /**
     * 错误报告导出选项构造器；所有字段都有安全默认值，可在构建前覆盖。
     */
    public static final class Builder {

        /** 公式注入防护，默认转义危险前缀。 */
        private FormulaInjectionPolicy formulaInjectionPolicy = FormulaInjectionPolicy.ESCAPE;
        /** 输出时区，默认 UTC，避免依赖 JVM 默认时区。 */
        private ZoneId zoneId = ZoneOffset.UTC;
        /** 默认不可取消，超时由 limits.timeout() 控制。 */
        private CancellationToken cancellationToken = CancellationToken.never();
        /** 默认资源上限。 */
        private ExcelLimits limits = ExcelLimits.defaults();
        /** 默认临时目录。 */
        private Path tempDirectory;

        /** 仅由外层类通过 {@link ErrorReportOptions#builder()} 创建。 */
        private Builder() {
        }

        /**
         * 设置字符串注入防护策略。
         *
         * @param value 非空策略
         * @return 当前构造器
         */
        public Builder formulaInjectionPolicy(FormulaInjectionPolicy value) {
            this.formulaInjectionPolicy = value;
            return this;
        }

        /**
         * 设置瞬时日期类型的显式输出时区。
         *
         * @param value 非空时区
         * @return 当前构造器
         */
        public Builder zoneId(ZoneId value) {
            this.zoneId = value;
            return this;
        }

        /**
         * 设置取消令牌。
         *
         * @param value 非空取消令牌
         * @return 当前构造器
         */
        public Builder cancellationToken(CancellationToken value) {
            this.cancellationToken = value;
            return this;
        }

        /**
         * 设置资源上限。
         *
         * @param value 非空资源上限
         * @return 当前构造器
         */
        public Builder limits(ExcelLimits value) {
            this.limits = value;
            return this;
        }

        /**
         * 设置临时目录。
         *
         * @param value 临时目录；null 表示使用引擎默认临时目录
         * @return 当前构造器
         */
        public Builder tempDirectory(Path value) {
            this.tempDirectory = value;
            return this;
        }

        /**
         * 校验必填字段并生成不可变选项。
         *
         * @return 错误报告导出选项
         * @throws NullPointerException 任一必填字段为 null 时抛出
         */
        public ErrorReportOptions build() {
            Objects.requireNonNull(formulaInjectionPolicy, "formulaInjectionPolicy must not be null");
            Objects.requireNonNull(zoneId, "zoneId must not be null");
            Objects.requireNonNull(cancellationToken, "cancellationToken must not be null");
            Objects.requireNonNull(limits, "limits must not be null");
            return new ErrorReportOptions(this);
        }
    }
}
