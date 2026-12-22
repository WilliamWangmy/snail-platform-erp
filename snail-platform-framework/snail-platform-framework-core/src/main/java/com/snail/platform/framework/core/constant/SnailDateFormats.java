package com.snail.platform.framework.core.constant;

import java.time.format.DateTimeFormatter;

/**
 * 全平台常用日期时间格式常量。
 */
public final class SnailDateFormats {

    /** 紧凑日期：yyyyMMdd。 */
    public static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    /** 紧凑月份：yyyyMM。 */
    public static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("yyyyMM");

    /** 展示用日期时间：yyyy-MM-dd HH:mm:ss。 */
    public static final DateTimeFormatter DATETIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 文件名时间戳：yyyyMMddHHmmss。 */
    public static final DateTimeFormatter FILE_STAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    /** ISO 日期：yyyy-MM-dd。 */
    public static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    /** ISO 带偏移时间：用于 UTC/时区展示。 */
    public static final DateTimeFormatter ISO_DATE_TIME = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private SnailDateFormats() {
    }
}
