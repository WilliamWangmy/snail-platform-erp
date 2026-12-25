package com.snail.platform.hrm.domain.common;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.hrm.api.error.HrmErrorCode;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;

/**
 * HRM 输入规范化规则：编码、工号、姓名、名称映射、原因/备注与幂等键统一在此校验。
 */
public final class HrmInputPolicy {

    /** 组织/岗位编码格式：首字符字母，总长 1-64，服务端统一转大写。 */
    private static final Pattern CODE = Pattern.compile("^[A-Z][A-Z0-9_-]{0,63}$");
    /** 工号格式：保留业务大小写，首字符字母或数字，总长 1-64。 */
    private static final Pattern EMPLOYEE_NO = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9_-]{0,63}$");
    /** 幂等键格式：1-64 个 ASCII 可见字符（不含空格）。 */
    private static final Pattern IDEMPOTENCY_KEY = Pattern.compile("^[\\x21-\\x7E]{1,64}$");
    /** 组织/岗位名称最大字符数。 */
    private static final int NAME_MAX = 255;
    /** 员工姓名最大字符数。 */
    private static final int EMPLOYEE_NAME_MAX = 128;
    /** 原因编码最大字符数。 */
    private static final int REASON_MAX = 64;
    /** 备注最大字符数。 */
    private static final int REMARK_MAX = 500;

    /** 工具类禁止实例化。 */
    private HrmInputPolicy() {
    }

    /**
     * 规范化组织/岗位编码：去首尾空白并转大写，格式非法返回请求错误。
     *
     * @param raw 原始编码
     * @return 规范化编码
     */
    public static String normalizeCode(String raw) {
        if (raw == null) {
            throw invalid();
        }
        String value = raw.trim().toUpperCase(Locale.ROOT);
        if (!CODE.matcher(value).matches()) {
            throw invalid();
        }
        return value;
    }

    /**
     * 规范化工号：仅去首尾空白，保留业务大小写并校验格式。
     *
     * @param raw 原始工号
     * @return 规范化工号
     */
    public static String normalizeEmployeeNo(String raw) {
        if (raw == null) {
            throw invalid();
        }
        String value = raw.trim();
        if (!EMPLOYEE_NO.matcher(value).matches()) {
            throw invalid();
        }
        return value;
    }

    /**
     * 规范化员工姓名：去首尾空白、不能为空且不超过 128 字符，不做翻译音译。
     *
     * @param raw 原始姓名
     * @return 规范化姓名
     */
    public static String normalizeEmployeeName(String raw) {
        if (raw == null) {
            throw invalid();
        }
        String value = raw.trim();
        long length = codePointCount(value);
        if (value.isEmpty() || length > EMPLOYEE_NAME_MAX) {
            throw invalid();
        }
        return value;
    }

    /**
     * 规范化动态资源名称映射：逐个校验受支持 Locale 与非空名称，返回规范化标签到名称的有序映射。
     *
     * @param rawNames 原始 locale→name 映射，可为空
     * @param localeValidator 原始语言标签到受支持 Locale 的校验器
     * @return 规范化语言标签到名称的映射
     */
    public static Map<String, String> normalizeNames(Map<String, String> rawNames,
                                                     Function<String, Locale> localeValidator) {
        Map<String, String> normalized = new LinkedHashMap<>();
        if (rawNames == null) {
            return normalized;
        }
        for (Map.Entry<String, String> entry : rawNames.entrySet()) {
            if (entry.getKey() == null || entry.getKey().isBlank()) {
                throw new BizException(HrmErrorCode.LOCALE_UNSUPPORTED);
            }
            Locale locale = localeValidator.apply(entry.getKey());
            String name = entry.getValue() == null ? null : entry.getValue().trim();
            if (name == null || name.isEmpty() || codePointCount(name) > NAME_MAX) {
                throw invalid();
            }
            String tag = locale.toLanguageTag();
            String previous = normalized.putIfAbsent(tag, name);
            // 同一规范语言标签的不同写法只允许对应同一个名称，避免冲突更新。
            if (previous != null && !previous.equals(name)) {
                throw invalid();
            }
        }
        return normalized;
    }

    /**
     * 规范化可选原因编码：去首尾空白，空白视为未提供，按 Unicode 字符数限制 64。
     *
     * @param raw 原始原因编码
     * @return 原因编码或 null
     */
    public static String normalizeReasonCode(String raw) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (codePointCount(value) > REASON_MAX) {
            throw invalid();
        }
        return value;
    }

    /**
     * 校验原始备注：保留操作人原文与空白，仅按 Unicode 字符数限制 500。
     *
     * @param raw 原始备注
     * @return 原始备注或 null
     */
    public static String normalizeRemark(String raw) {
        if (raw == null) {
            return null;
        }
        if (codePointCount(raw) > REMARK_MAX) {
            throw invalid();
        }
        return raw;
    }

    /**
     * 规范化可选个人资料文本：去首尾空白、空白视为未提供，并按字符数上限校验。
     *
     * @param raw 原始文本
     * @param maxLength 最大 Unicode 字符数
     * @return 去空白后的文本或 null
     */
    public static String normalizeOptionalText(String raw, int maxLength) {
        if (raw == null) {
            return null;
        }
        String value = raw.trim();
        if (value.isEmpty()) {
            return null;
        }
        if (codePointCount(value) > maxLength) {
            throw invalid();
        }
        return value;
    }

    /**
     * 校验幂等键：缺失、超长或包含非可见 ASCII 字符均拒绝。
     *
     * @param key 请求头原值
     * @return 原幂等键
     */
    public static String requireIdempotencyKey(String key) {
        if (key == null || !IDEMPOTENCY_KEY.matcher(key).matches()) {
            throw invalid();
        }
        return key;
    }

    /**
     * 按 Unicode 码点统计字符数，避免代理对按 UTF-16 长度重复计算。
     *
     * @param value 文本
     * @return 码点数
     */
    public static long codePointCount(String value) {
        return value.codePointCount(0, value.length());
    }

    /**
     * 构造请求非法业务异常。
     *
     * @return 请求非法异常
     */
    private static BizException invalid() {
        return new BizException(HrmErrorCode.REQUEST_INVALID);
    }
}
