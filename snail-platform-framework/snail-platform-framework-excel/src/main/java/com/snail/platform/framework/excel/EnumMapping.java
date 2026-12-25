package com.snail.platform.framework.excel;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 枚举常量的显式显示文本映射，导出与导入共用同一份映射，禁止依赖枚举名猜测。
 *
 * <p>每个常量可配置字面显示文本或消息 key；二者都没有的常量视为未映射，遇到时导出或导入均报错，不伪造默认值。</p>
 *
 * @param <E> 枚举类型
 */
public final class EnumMapping<E extends Enum<E>> {

    /** 映射所属枚举类型，用于运行时类型校验。 */
    private final Class<E> enumType;
    /** 每个已映射常量对应的显示标签定义，保持声明顺序。 */
    private final Map<E, Label> labels;

    /**
     * 私有构造，仅由构造器生成。
     *
     * @param enumType 枚举类型
     * @param labels 标签映射
     */
    private EnumMapping(Class<E> enumType, Map<E, Label> labels) {
        this.enumType = enumType;
        this.labels = Collections.unmodifiableMap(new LinkedHashMap<>(labels));
    }

    /**
     * 创建枚举映射构造器。
     *
     * @param enumType 枚举类型，不能为空
     * @param <E> 枚举类型参数
     * @return 新的构造器
     */
    public static <E extends Enum<E>> Builder<E> builder(Class<E> enumType) {
        return new Builder<>(Objects.requireNonNull(enumType, "enumType must not be null"));
    }

    /**
     * @return 映射所属枚举类型
     */
    public Class<E> enumType() {
        return enumType;
    }

    /**
     * 判断枚举常量是否已显式映射。
     *
     * @param value 枚举常量
     * @return 是否已配置显示标签
     */
    public boolean isMapped(E value) {
        return value != null && labels.containsKey(value);
    }

    /**
     * 解析枚举常量的显示文本。key 优先经解析器本地化，解析失败回退字面值或 key 本身。
     *
     * @param value 枚举常量
     * @param resolver 可选文本解析器
     * @return 显示文本；未映射时返回 null
     */
    public String labelOf(E value, ExcelTextResolver resolver) {
        Label label = value == null ? null : labels.get(value);
        if (label == null) {
            return null;
        }
        if (label.key != null && resolver != null) {
            String resolved = resolver.resolve(label.key);
            if (resolved != null && !resolved.isBlank()) {
                return resolved;
            }
        }
        return label.literal != null ? label.literal : label.key;
    }

    /**
     * 构造导入查表：所有字面文本、key 文本及解析后的显示文本都作为可接受输入，重复文本视为配置错误。
     *
     * @param resolver 可选文本解析器
     * @return 不可变的显示文本到枚举常量的查表
     * @throws IllegalArgumentException 不同常量解析出相同显示文本时抛出
     */
    public Map<String, E> lookup(ExcelTextResolver resolver) {
        Map<String, E> result = new LinkedHashMap<>();
        for (Map.Entry<E, Label> entry : labels.entrySet()) {
            Set<String> candidates = new LinkedHashSet<>();
            Label label = entry.getValue();
            if (label.literal != null) {
                candidates.add(label.literal);
            }
            if (label.key != null) {
                candidates.add(label.key);
                if (resolver != null) {
                    String resolved = resolver.resolve(label.key);
                    if (resolved != null && !resolved.isBlank()) {
                        candidates.add(resolved);
                    }
                }
            }
            for (String candidate : candidates) {
                E existing = result.putIfAbsent(candidate, entry.getKey());
                if (existing != null && existing != entry.getKey()) {
                    throw new IllegalArgumentException("duplicate enum label for " + enumType.getSimpleName());
                }
            }
        }
        return Collections.unmodifiableMap(result);
    }

    /**
     * 单个枚举常量的标签定义：字面值或消息 key 至少配置其一。
     */
    private static final class Label {
        /** 字面显示文本，可为空。 */
        private final String literal;
        /** 消息 key，可为空。 */
        private final String key;

        /**
         * 构造标签。
         *
         * @param literal 字面显示文本
         * @param key 消息 key
         */
        private Label(String literal, String key) {
            this.literal = literal;
            this.key = key;
        }
    }

    /**
     * 枚举映射构造器，重复配置同一常量时以最后一次为准但会拒绝空标签。
     *
     * @param <E> 枚举类型
     */
    public static final class Builder<E extends Enum<E>> {

        /** 映射所属枚举类型。 */
        private final Class<E> enumType;
        /** 已配置的标签，保持配置顺序。 */
        private final Map<E, Label> labels = new LinkedHashMap<>();

        /**
         * 构造器仅由 {@link EnumMapping#builder(Class)} 创建。
         *
         * @param enumType 枚举类型
         */
        private Builder(Class<E> enumType) {
            this.enumType = enumType;
        }

        /**
         * 为枚举常量配置字面显示文本。
         *
         * @param value 枚举常量
         * @param literal 非空显示文本
         * @return 当前构造器
         */
        public Builder<E> option(E value, String literal) {
            Objects.requireNonNull(value, "value must not be null");
            if (literal == null || literal.isBlank()) {
                throw new IllegalArgumentException("enum literal must not be blank");
            }
            labels.put(value, new Label(literal, null));
            return this;
        }

        /**
         * 为枚举常量配置消息 key 显示名。
         *
         * @param value 枚举常量
         * @param messageKey 非空消息 key
         * @return 当前构造器
         */
        public Builder<E> optionKey(E value, String messageKey) {
            Objects.requireNonNull(value, "value must not be null");
            if (messageKey == null || messageKey.isBlank()) {
                throw new IllegalArgumentException("enum messageKey must not be blank");
            }
            labels.put(value, new Label(null, messageKey));
            return this;
        }

        /**
         * 生成不可变枚举映射。
         *
         * @return 枚举映射
         * @throws IllegalArgumentException 未配置任何常量时抛出，避免空映射被误用
         */
        public EnumMapping<E> build() {
            if (labels.isEmpty()) {
                throw new IllegalArgumentException("enumMapping must define at least one option");
            }
            return new EnumMapping<>(enumType, labels);
        }
    }
}
