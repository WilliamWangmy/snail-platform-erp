package com.snail.platform.framework.core.util;

import cn.hutool.core.util.StrUtil;

/**
 * 字符串工具统一出口。
 *
 * <p>基于 Hutool 封装常用字符串能力，避免各模块自行选择不同工具库导致口径不一致。</p>
 */
public final class StringUtils {

    private StringUtils() {
    }

    /**
     * 判断字符串是否为空白串。
     *
     * @param value 待判断字符串
     * @return 空值或仅空白字符时为 true
     */
    public static boolean isBlank(CharSequence value) {
        return StrUtil.isBlank(value);
    }

    /**
     * 判断字符串是否非空白。
     *
     * @param value 待判断字符串
     * @return 非空白时为 true
     */
    public static boolean isNotBlank(CharSequence value) {
        return StrUtil.isNotBlank(value);
    }

    /**
     * 去除首尾空白，null 转为空串。
     *
     * @param value 原字符串
     * @return 处理后的字符串
     */
    public static String trimToEmpty(CharSequence value) {
        return StrUtil.trimToEmpty(value);
    }

    /**
     * 拼接字符串，null 元素忽略。
     *
     * @param separator 分隔符
     * @param values 待拼接元素
     * @return 拼接结果
     */
    public static String join(CharSequence separator, Object... values) {
        return StrUtil.join(separator, values);
    }

    /**
     * 驼峰命名转下划线命名。
     *
     * @param value 驼峰字符串
     * @return 下划线字符串
     */
    public static String camelToUnderline(String value) {
        return StrUtil.toUnderlineCase(value);
    }

    /**
     * 下划线命名转驼峰命名。
     *
     * @param value 下划线字符串
     * @return 驼峰字符串
     */
    public static String underlineToCamel(String value) {
        return StrUtil.toCamelCase(value);
    }

    /**
     * 空字符串转默认值。
     *
     * @param value 原字符串
     * @param defaultValue 默认值
     * @return 原值非空白时返回原值，否则返回默认值
     */
    public static String defaultIfBlank(CharSequence value, String defaultValue) {
        return StrUtil.blankToDefault(value, defaultValue);
    }
}
