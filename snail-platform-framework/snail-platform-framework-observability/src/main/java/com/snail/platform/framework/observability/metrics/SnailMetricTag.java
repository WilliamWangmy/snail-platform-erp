package com.snail.platform.framework.observability.metrics;

import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 已通过白名单校验的指标标签值对象；构造入口只接受枚举常量或显式白名单，拒绝任意动态字符串。
 */
public final class SnailMetricTag {

    /** 标签值形状：1-64 位标识符字符，限制长度与空白，防止长文本、路径或序列化对象成为标签。 */
    private static final Pattern VALUE_PATTERN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,63}");

    /** 标签键，限定为受控的 {@link SnailMetricTagKey} 枚举。 */
    private final SnailMetricTagKey key;

    /** 已校验的标签值。 */
    private final String value;

    /** 仅由本类静态工厂在完成校验后创建。 */
    private SnailMetricTag(SnailMetricTagKey key, String value) {
        this.key = key;
        this.value = value;
    }

    /**
     * 用枚举常量生成标签，天然只有有限取值。
     *
     * @param key 标签键
     * @param value 枚举值
     * @return 已校验的标签
     */
    public static SnailMetricTag of(SnailMetricTagKey key, Enum<?> value) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(value, "value");
        return new SnailMetricTag(key, requireValidValue(value.name()));
    }

    /**
     * 用业务声明的有限字符串白名单生成标签；不在白名单内的值直接拒绝，防止动态值混入。
     *
     * @param key 标签键
     * @param value 标签值
     * @param allowedValues 业务声明的有限允许集合
     * @return 已校验的标签
     */
    public static SnailMetricTag of(SnailMetricTagKey key, String value, Set<String> allowedValues) {
        Objects.requireNonNull(key, "key");
        if (value == null || allowedValues == null || !allowedValues.contains(value)) {
            throw new IllegalArgumentException("Metric tag value is not in the declared whitelist for tag: " + key.tagName());
        }
        return new SnailMetricTag(key, requireValidValue(value));
    }

    /** 返回标签键。 */
    public SnailMetricTagKey key() {
        return key;
    }

    /** 返回已校验的标签值。 */
    public String value() {
        return value;
    }

    /** 校验标签值形状，非法值在进入注册表前即失败，避免产生不可控指标名或标签。 */
    private static String requireValidValue(String value) {
        if (!VALUE_PATTERN.matcher(value).matches()) {
            throw new IllegalArgumentException(
                    "Invalid metric tag value: must match [A-Za-z0-9][A-Za-z0-9._-]{0,63}");
        }
        return value;
    }

    /** 按标签键和值判断相等。 */
    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof SnailMetricTag that)) {
            return false;
        }
        return key == that.key && value.equals(that.value);
    }

    /** 与 equals 一致的哈希值。 */
    @Override
    public int hashCode() {
        return Objects.hash(key, value);
    }

    /** 返回可读的标签文本，仅用于排查，不包含敏感内容。 */
    @Override
    public String toString() {
        return key.tagName() + "=" + value;
    }
}
