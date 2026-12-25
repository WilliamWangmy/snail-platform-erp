package com.snail.platform.framework.observability.logging;

import org.springframework.util.StringUtils;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 可复用的日志脱敏入口：按敏感键整体处理，对普通值只替换其中命中的卡号、证件号片段。
 *
 * <p>本类没有副作用，不修改入参，不写出原值，供日志、审计和异常信息组装方显式调用。</p>
 */
public final class SensitiveDataMasker {

    /** 敏感键命中后的固定掩码，不保留原值长度。 */
    public static final String MASK = "***";

    /** 内置敏感键；统一存为去分隔符的小写形态，便于匹配各种命名变体。 */
    private static final Set<String> DEFAULT_SENSITIVE_KEYS = Set.of(
            "password", "passwd", "secret", "token", "accesstoken", "refreshtoken",
            "authorization", "cookie", "setcookie");

    /** 18 位居民身份证，限定出生日期与顺序码形状，减少把普通长数字误判为证件号。 */
    private static final Pattern ID_CARD_18 = Pattern.compile(
            "(?<![0-9A-Za-z])[1-9][0-9]{5}(?:19|20)[0-9]{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12][0-9]|3[01])[0-9]{3}[0-9Xx](?![0-9A-Za-z])");

    /** 15 位旧版居民身份证，同样限定地区码首位与出生日期形状。 */
    private static final Pattern ID_CARD_15 = Pattern.compile(
            "(?<![0-9A-Za-z])[1-9][0-9]{5}[0-9]{2}(?:0[1-9]|1[0-2])(?:0[1-9]|[12][0-9]|3[01])[0-9]{3}(?![0-9A-Za-z])");

    /** 银行卡号：16-19 位数字，允许每 4 位之间的空格或连字符分组。 */
    private static final Pattern BANK_CARD = Pattern.compile(
            "(?<![0-9])[0-9]{4}(?:[ -]?[0-9]{4}){3}(?:[ -]?[0-9]{1,3})?(?![0-9])");

    /** 合并内置与业务扩展后的敏感键集合，实例创建后不再变化。 */
    private final Set<String> sensitiveKeys;

    /** 是否实际执行脱敏；false 时入口原样返回，用于显式关闭日志辅助。 */
    private final boolean enabled;

    /** 命中后的处理方式。 */
    private final Mode mode;

    /** 脱敏模式。 */
    public enum Mode {
        /** 用固定掩码或尾号掩码替换敏感内容。 */
        MASK,
        /** 命中敏感键或敏感模式时返回 null，由调用方省略该字段。 */
        OMIT
    }

    /** 使用内置敏感键与掩码模式创建入口。 */
    public SensitiveDataMasker(boolean enabled) {
        this(enabled, List.of(), Mode.MASK);
    }

    /** 使用内置敏感键、业务扩展键与掩码模式创建入口。 */
    public SensitiveDataMasker(boolean enabled, Collection<String> extraSensitiveKeys) {
        this(enabled, extraSensitiveKeys, Mode.MASK);
    }

    /**
     * 创建入口并立即合并敏感键；扩展键与内置键遵循相同的归一化规则。
     *
     * @param enabled 是否执行脱敏
     * @param extraSensitiveKeys 业务扩展敏感键，可为空
     * @param mode 命中后的处理方式
     */
    public SensitiveDataMasker(boolean enabled, Collection<String> extraSensitiveKeys, Mode mode) {
        this.enabled = enabled;
        this.mode = Objects.requireNonNull(mode, "mode");
        Set<String> keys = new LinkedHashSet<>(DEFAULT_SENSITIVE_KEYS);
        if (extraSensitiveKeys != null) {
            for (String key : extraSensitiveKeys) {
                String normalized = normalize(key);
                if (!normalized.isEmpty()) {
                    keys.add(normalized);
                }
            }
        }
        this.sensitiveKeys = Set.copyOf(keys);
    }

    /**
     * 追加业务敏感键并返回新实例，原实例保持不变，避免共享实例被并发修改。
     *
     * @param extraSensitiveKeys 追加的键名
     * @return 合并后的新实例
     */
    public SensitiveDataMasker withExtraSensitiveKeys(Collection<String> extraSensitiveKeys) {
        Set<String> merged = new LinkedHashSet<>(sensitiveKeys);
        if (extraSensitiveKeys != null) {
            merged.addAll(extraSensitiveKeys);
        }
        return new SensitiveDataMasker(enabled, merged, mode);
    }

    /**
     * 切换命中处理方式并返回新实例，原实例保持不变。
     *
     * @param mode 新的处理方式
     * @return 使用新模式的新实例
     */
    public SensitiveDataMasker withMode(Mode mode) {
        return new SensitiveDataMasker(enabled, sensitiveKeys, mode);
    }

    /** 当前是否启用脱敏。 */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * 脱敏单个键值：敏感键整体掩码或省略；其他值只替换其中命中的卡号、证件号片段。
     * null 与空串原样返回，空键名只做值模式识别，关闭时完全原样返回。
     *
     * @param key 字段名，可为空
     * @param value 原始值，可为空
     * @return 脱敏后的值；省略模式命中时返回 null
     */
    public String mask(String key, String value) {
        if (!enabled || value == null || value.isEmpty()) {
            return value;
        }
        if (isSensitiveKey(key)) {
            return mode == Mode.OMIT ? null : MASK;
        }
        String maskedValue = replaceAll(ID_CARD_18, value);
        maskedValue = replaceAll(ID_CARD_15, maskedValue);
        maskedValue = replaceAll(BANK_CARD, maskedValue);
        if (maskedValue.equals(value)) {
            return value;
        }
        return mode == Mode.OMIT ? null : maskedValue;
    }

    /** 判断字段名是否敏感：归一化后要求完整匹配内置或扩展键，或以该键结尾以覆盖前缀式命名。 */
    private boolean isSensitiveKey(String key) {
        if (!StringUtils.hasText(key)) {
            return false;
        }
        String compact = normalize(key);
        for (String sensitiveKey : sensitiveKeys) {
            if (compact.equals(sensitiveKey) || compact.endsWith(sensitiveKey)) {
                return true;
            }
        }
        return false;
    }

    /** 去掉分隔符并转小写，使 set-cookie、X-Auth-Token、refresh_token 等写法落到同一可比形态。 */
    private static String normalize(String key) {
        if (key == null) {
            return "";
        }
        StringBuilder normalized = new StringBuilder(key.length());
        for (int i = 0; i < key.length(); i++) {
            char current = key.charAt(i);
            if (current == '-' || current == '_' || current == '.' || Character.isWhitespace(current)) {
                continue;
            }
            normalized.append(Character.toLowerCase(current));
        }
        return normalized.toString();
    }

    /** 替换一段值中全部命中的模式，未命中时返回原引用，避免额外分配。 */
    private static String replaceAll(Pattern pattern, String value) {
        Matcher matcher = pattern.matcher(value);
        StringBuilder result = null;
        while (matcher.find()) {
            if (result == null) {
                result = new StringBuilder(value.length());
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement(maskMatchedValue(matcher.group())));
        }
        if (result == null) {
            return value;
        }
        matcher.appendTail(result);
        return result.toString();
    }

    /** 命中片段保留末尾 4 位字母数字，其余替换为星号，分隔符原样保留以便识别格式。 */
    private static String maskMatchedValue(String matched) {
        char[] chars = matched.toCharArray();
        int remainingVisible = 4;
        for (int i = chars.length - 1; i >= 0; i--) {
            if (!Character.isLetterOrDigit(chars[i])) {
                continue;
            }
            if (remainingVisible > 0) {
                remainingVisible--;
            } else {
                chars[i] = '*';
            }
        }
        return new String(chars);
    }
}
