package com.snail.platform.framework.excel;

import com.snail.platform.framework.excel.convert.CellConverter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * 显式列契约：同时声明导出列顺序、表头字面值/消息 key、别名、宽度、类型转换与导入必填性。
 *
 * <p>列顺序只由声明列表顺序决定，不读取业务 DTO 字段顺序、Map 遍历顺序或注解。导入时默认按表头文本匹配列，
 * 文件中的物理列顺序不决定业务值顺序；也可用 {@link #columnIndex()} 显式绑定 0 开始的 Excel 列索引，
 * 此时索引优先于表头文本定位，表头文本只做一致性校验。所有声明列都必须在表头出现，{@code required} 控制每个数据行该列值是否允许为空。</p>
 *
 * @param <T> 导出时的行数据类型；仅用于导入时可为任意类型
 */
public final class ExcelColumn<T> {

    /** 稳定的列标识，用于 RowError 定位与 ImportedRow 取值。 */
    private final String id;
    /** 表头字面值；headerKey 缺失时作为显示名，存在时仍作为导入可接受文本。 */
    private final String header;
    /** 可选表头消息 key；导出优先本地化显示，导入可作为可接受文本。 */
    private final String headerKey;
    /** 导入可额外接受的表头别名，可按消息 key 或字面值处理。 */
    private final List<String> aliases;
    /** 可选导出列宽（字符数，1..255）；null 表示不显式设置。 */
    private final Integer width;
    /** 导入时显式绑定的 0 开始 Excel 列索引；null 表示按表头文本匹配，导出时忽略。 */
    private final Integer columnIndex;
    /** 导入时该列每个数据行是否必须非空。 */
    private final boolean required;
    /** 导入时是否裁剪该列文本首尾空白，默认 false 以保留业务含义。 */
    private final boolean trim;
    /** 该列文本长度上限，null 表示只使用全局 ExcelLimits 上限。 */
    private final Integer maxTextLength;
    /** 声明的目标类型，决定导入默认转换与枚举/自定义转换器配套关系。 */
    private final Class<?> valueType;
    /** 可选自定义转换器，声明后优先于默认类型转换。 */
    private final CellConverter<?> converter;
    /** 可选枚举显式映射，存在时 valueType 必须与该枚举类型一致。 */
    private final EnumMapping<?> enumMapping;
    /** 导出时从行对象提取值的函数；仅导入列可为 null。 */
    private final Function<? super T, ?> valueExtractor;
    /** 可选示例文本，仅作为契约元数据，首期不写入模板。 */
    private final String example;

    /** 私有构造，仅由 Builder 创建。 */
    private ExcelColumn(Builder<T> builder) {
        this.id = builder.id;
        this.header = builder.header;
        this.headerKey = builder.headerKey;
        this.aliases = List.copyOf(builder.aliases);
        this.width = builder.width;
        this.columnIndex = builder.columnIndex;
        this.required = builder.required;
        this.trim = builder.trim;
        this.maxTextLength = builder.maxTextLength;
        this.valueType = builder.valueType;
        this.converter = builder.converter;
        this.enumMapping = builder.enumMapping;
        this.valueExtractor = builder.valueExtractor;
        this.example = builder.example;
    }

    /**
     * 创建列契约构造器。
     *
     * @param id 稳定的列标识，非空
     * @param <T> 导出时的行数据类型
     * @return 新的构造器
     */
    public static <T> Builder<T> builder(String id) {
        return new Builder<>(id);
    }

    /**
     * @return 列标识
     */
    public String id() {
        return id;
    }

    /**
     * @return 表头字面值，可能为 null（仅配置了 headerKey 时）
     */
    public String header() {
        return header;
    }

    /**
     * @return 表头消息 key，可能为 null
     */
    public String headerKey() {
        return headerKey;
    }

    /**
     * @return 不可变的表头别名列表
     */
    public List<String> aliases() {
        return aliases;
    }

    /**
     * @return 导出列宽（字符数），可能为 null
     */
    public Integer width() {
        return width;
    }

    /**
     * 导入时显式绑定的 0 开始 Excel 列索引（A 列为 0）；null 表示按表头文本匹配。
     *
     * @return 显式列索引或 null
     */
    public Integer columnIndex() {
        return columnIndex;
    }

    /**
     * @return 导入时该列是否必须非空
     */
    public boolean required() {
        return required;
    }

    /**
     * @return 导入时是否裁剪该列文本首尾空白
     */
    public boolean trim() {
        return trim;
    }

    /**
     * @return 该列文本长度上限，null 表示使用全局上限
     */
    public Integer maxTextLength() {
        return maxTextLength;
    }

    /**
     * @return 声明的目标类型
     */
    public Class<?> valueType() {
        return valueType;
    }

    /**
     * @return 自定义转换器，可能为 null
     */
    public CellConverter<?> converter() {
        return converter;
    }

    /**
     * @return 枚举显式映射，可能为 null
     */
    public EnumMapping<?> enumMapping() {
        return enumMapping;
    }

    /**
     * @return 导出取值函数，可能为 null（仅导入列）
     */
    public Function<? super T, ?> valueExtractor() {
        return valueExtractor;
    }

    /**
     * @return 可选示例文本，可能为 null
     */
    public String example() {
        return example;
    }

    /**
     * 解析导出时使用的表头文本：优先 headerKey 经解析器本地化，否则回退字面值或 key。
     *
     * @param resolver 可选文本解析器
     * @return 导出表头显示文本，不裁剪空白
     */
    public String resolvedHeader(ExcelTextResolver resolver) {
        if (headerKey != null && resolver != null) {
            String resolved = resolver.resolve(headerKey);
            if (resolved != null && !resolved.isBlank()) {
                return resolved;
            }
        }
        return header != null ? header : headerKey;
    }

    /**
     * 列出导入时可接受的表头文本（已去除首尾空白），包含解析后的表头、字面值、key 及别名。
     *
     * @param resolver 可选文本解析器
     * @return 去重后的可接受表头文本集合
     */
    Set<String> matchingLabels(ExcelTextResolver resolver) {
        Set<String> result = new LinkedHashSet<>();
        addStrippedLabel(result, resolvedHeader(resolver));
        addStrippedLabel(result, header);
        addStrippedLabel(result, headerKey);
        for (String alias : aliases) {
            addStrippedLabel(result, alias);
            if (resolver != null) {
                addStrippedLabel(result, resolver.resolve(alias));
            }
        }
        return result;
    }

    /**
     * 仅在文本非空时去空白后加入集合，避免把 null 或空表头当作可匹配标签。
     *
     * @param target 目标集合
     * @param raw 原始文本
     */
    private static void addStrippedLabel(Set<String> target, String raw) {
        if (raw != null) {
            String stripped = raw.strip();
            if (!stripped.isEmpty()) {
                target.add(stripped);
            }
        }
    }

    /**
     * 列契约构造器，最终由 {@link #build()} 校验并生成不可变列定义。
     *
     * @param <T> 导出时的行数据类型
     */
    public static final class Builder<T> {

        /** 列标识。 */
        private final String id;
        /** 表头字面值。 */
        private String header;
        /** 表头消息 key。 */
        private String headerKey;
        /** 表头别名。 */
        private final List<String> aliases = new ArrayList<>();
        /** 导出列宽。 */
        private Integer width;
        /** 导入显式列索引，null 表示按表头文本匹配。 */
        private Integer columnIndex;
        /** 导入值必填。 */
        private boolean required;
        /** 导入文本裁剪。 */
        private boolean trim;
        /** 列级文本长度上限。 */
        private Integer maxTextLength;
        /** 声明的目标类型，默认 String。 */
        private Class<?> valueType = String.class;
        /** 自定义转换器。 */
        private CellConverter<?> converter;
        /** 枚举显式映射。 */
        private EnumMapping<?> enumMapping;
        /** 导出取值函数。 */
        private Function<? super T, ?> valueExtractor;
        /** 示例文本。 */
        private String example;

        /**
         * 构造器仅由 {@link ExcelColumn#builder(String)} 创建。
         *
         * @param id 列标识
         */
        private Builder(String id) {
            this.id = id;
        }

        /**
         * 设置表头字面值。
         *
         * @param value 非空表头字面值
         * @return 当前构造器
         */
        public Builder<T> header(String value) {
            this.header = value;
            return this;
        }

        /**
         * 设置表头消息 key。
         *
         * @param value 非空消息 key
         * @return 当前构造器
         */
        public Builder<T> headerKey(String value) {
            this.headerKey = value;
            return this;
        }

        /**
         * 追加一个或多个导入表头别名。
         *
         * @param values 别名文本或消息 key
         * @return 当前构造器
         */
        public Builder<T> aliases(String... values) {
            for (String value : values) {
                if (value != null) {
                    aliases.add(value);
                }
            }
            return this;
        }

        /**
         * 设置导出列宽（字符数，1..255）。
         *
         * @param value 列宽字符数
         * @return 当前构造器
         */
        public Builder<T> width(int value) {
            this.width = value;
            return this;
        }

        /**
         * 设置导入时显式绑定的 0 开始 Excel 列索引（例如 A 列传 0）；设置后优先于表头文本匹配。
         * 若该位置存在非空表头，其文本仍必须是本列声明的表头或别名之一，否则结构校验失败。
         *
         * @param value 0 开始的 Excel 列索引
         * @return 当前构造器
         */
        public Builder<T> columnIndex(int value) {
            this.columnIndex = value;
            return this;
        }

        /**
         * 设置导入时该列每个数据行必须非空。
         *
         * @param value 是否必填
         * @return 当前构造器
         */
        public Builder<T> required(boolean value) {
            this.required = value;
            return this;
        }

        /**
         * 设置导入时该列每个数据行必须非空（等价 required(true)）。
         *
         * @return 当前构造器
         */
        public Builder<T> required() {
            this.required = true;
            return this;
        }

        /**
         * 设置导入时是否裁剪该列文本首尾空白，默认 false。
         *
         * @param value 是否裁剪
         * @return 当前构造器
         */
        public Builder<T> trim(boolean value) {
            this.trim = value;
            return this;
        }

        /**
         * 设置导入时裁剪该列文本首尾空白（等价 trim(true)）。
         *
         * @return 当前构造器
         */
        public Builder<T> trim() {
            this.trim = true;
            return this;
        }

        /**
         * 设置该列文本长度上限（1..32767），实际生效值还受全局 ExcelLimits 约束取较小者。
         *
         * @param value 列级最大字符数
         * @return 当前构造器
         */
        public Builder<T> maxTextLength(int value) {
            this.maxTextLength = value;
            return this;
        }

        /**
         * 设置声明的目标类型，导入默认转换器按该类型解码；默认 String。
         *
         * @param value 目标类型
         * @return 当前构造器
         */
        public Builder<T> valueType(Class<?> value) {
            this.valueType = value;
            return this;
        }

        /**
         * 设置自定义转换器，同时用于导入解码与导出编码；设置后优先于默认类型转换。
         *
         * @param value 转换器
         * @return 当前构造器
         */
        public Builder<T> converter(CellConverter<?> value) {
            this.converter = value;
            return this;
        }

        /**
         * 设置枚举显式映射，并把声明类型同步为该枚举类型。
         *
         * @param value 枚举映射
         * @param <E> 枚举类型
         * @return 当前构造器
         */
        public <E extends Enum<E>> Builder<T> enumMapping(EnumMapping<E> value) {
            this.enumMapping = value;
            if (value != null) {
                this.valueType = value.enumType();
            }
            return this;
        }

        /**
         * 设置导出取值函数，按声明顺序逐列从行对象取值。
         *
         * @param value 取值函数
         * @return 当前构造器
         */
        public Builder<T> valueExtractor(Function<? super T, ?> value) {
            this.valueExtractor = value;
            return this;
        }

        /**
         * 设置示例文本，仅作为契约元数据保存。
         *
         * @param value 示例文本
         * @return 当前构造器
         */
        public Builder<T> example(String value) {
            this.example = value;
            return this;
        }

        /**
         * 校验并生成不可变列定义。
         *
         * @return 列定义
         * @throws IllegalArgumentException 列标识/表头为空、宽度或长度越界、枚举映射与声明类型不一致时抛出
         */
        public ExcelColumn<T> build() {
            if (id == null || id.isBlank()) {
                throw new IllegalArgumentException("column id must not be blank");
            }
            if ((header == null || header.isBlank()) && (headerKey == null || headerKey.isBlank())) {
                throw new IllegalArgumentException("column header or headerKey must not be blank: " + id);
            }
            if (width != null && (width < 1 || width > 255)) {
                throw new IllegalArgumentException("column width out of range (1..255): " + width);
            }
            if (columnIndex != null && (columnIndex < 0 || columnIndex >= ExcelLimits.ABSOLUTE_MAX_COLUMNS)) {
                throw new IllegalArgumentException("column columnIndex out of range: " + columnIndex);
            }
            if (maxTextLength != null && (maxTextLength < 1 || maxTextLength > ExcelLimits.ABSOLUTE_MAX_TEXT_LENGTH)) {
                throw new IllegalArgumentException("column maxTextLength out of range: " + maxTextLength);
            }
            Objects.requireNonNull(valueType, "valueType must not be null");
            if (enumMapping != null && valueType != enumMapping.enumType()) {
                throw new IllegalArgumentException("enumMapping requires valueType to be " + enumMapping.enumType().getName());
            }
            return new ExcelColumn<>(this);
        }
    }
}
