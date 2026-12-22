package com.snail.platform.framework.core.util;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 敏感信息形态保留式脱敏工具。
 */
public final class MaskUtils {

    /** 邮箱脱敏正则：保留本地部分首字符与域名。 */
    private static final Pattern EMAIL = Pattern.compile("^(.).*(@.+)$");

    /** 大陆手机号脱敏正则：保留前 3 位与后 4 位。 */
    private static final Pattern PHONE = Pattern.compile("(\\d{3})\\d{4}(\\d{4})");

    /** 形态不合法时的兜底掩码。 */
    private static final String FALLBACK_MASK = "****";

    private MaskUtils() {
    }

    /**
     * 邮箱脱敏：a***@domain.com。
     *
     * @param email 邮箱
     * @return 脱敏结果，空值返回原值，非法形态返回兜底掩码
     */
    public static String maskEmail(String email) {
        if (email == null || email.isBlank()) {
            return email;
        }
        String trimmed = email.trim();
        Matcher matcher = EMAIL.matcher(trimmed);
        // 非邮箱形态不保留可辨识片段
        return matcher.matches() ? matcher.replaceFirst("$1***$2") : FALLBACK_MASK;
    }

    /**
     * 手机号脱敏：138****1111。
     *
     * @param phone 手机号
     * @return 脱敏结果，空值返回原值，非法形态返回兜底掩码
     */
    public static String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) {
            return phone;
        }
        // 去掉空格、括号、连字符与点号
        String digits = phone.trim().replaceAll("[\\s()\\-.]", "");
        // 去掉 +86/0086 国家码
        if (digits.startsWith("0086")) {
            digits = digits.substring(4);
        } else if (digits.startsWith("+86")) {
            digits = digits.substring(3);
        }
        Matcher matcher = PHONE.matcher(digits);
        // 仅处理 11 位大陆手机号
        return matcher.matches() ? matcher.replaceFirst("$1****$2") : FALLBACK_MASK;
    }

    /**
     * 身份证号脱敏：保留前 3 位与后 4 位。
     *
     * @param idCard 身份证号
     * @return 脱敏结果
     */
    public static String maskIdCard(String idCard) {
        if (idCard == null || idCard.isBlank()) {
            return idCard;
        }
        String value = idCard.trim();
        // 15/18 位身份证号保留前 3 后 4
        if (value.length() < 8) {
            return FALLBACK_MASK;
        }
        return value.substring(0, 3) + "*".repeat(value.length() - 7) + value.substring(value.length() - 4);
    }

    /**
     * 银行卡号脱敏：保留前 4 位与后 4 位。
     *
     * @param bankCard 银行卡号
     * @return 脱敏结果
     */
    public static String maskBankCard(String bankCard) {
        if (bankCard == null || bankCard.isBlank()) {
            return bankCard;
        }
        // 先去掉空格与连字符
        String digits = bankCard.trim().replaceAll("[\\s-]", "");
        if (digits.length() <= 8) {
            return FALLBACK_MASK;
        }
        return digits.substring(0, 4)
                + "*".repeat(digits.length() - 8)
                + digits.substring(digits.length() - 4);
    }
}
