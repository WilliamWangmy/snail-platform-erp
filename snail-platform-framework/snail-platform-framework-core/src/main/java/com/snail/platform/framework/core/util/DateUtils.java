package com.snail.platform.framework.core.util;

import com.snail.platform.framework.core.constant.SnailConstants;
import com.snail.platform.framework.core.constant.SnailDateFormats;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Objects;

/**
 * 时间转换与格式化工具。
 *
 * <p>时间统一以 UTC Instant 存储，展示时由调用方显式传入目标时区。</p>
 */
public final class DateUtils {

    private DateUtils() {
    }

    /**
     * 按指定时区与格式格式化 Instant。
     *
     * @param instant 时刻，可为空
     * @param zone 目标时区，为空时使用 UTC
     * @param formatter 时间格式，不得为空
     * @return 格式化字符串，入参为空时返回 null
     */
    public static String format(Instant instant, ZoneId zone, DateTimeFormatter formatter) {
        if (instant == null) {
            return null;
        }
        Objects.requireNonNull(formatter, "formatter must not be null");
        // 未指定时区按 UTC 展示，避免依赖 JVM 默认时区
        ZoneId targetZone = zone == null ? SnailConstants.UTC : zone;
        return formatter.format(instant.atZone(targetZone));
    }

    /**
     * 格式化本地日期时间。
     *
     * @param dateTime 本地时间，可为空
     * @param formatter 时间格式
     * @return 格式化字符串，入参为空时返回 null
     */
    public static String format(LocalDateTime dateTime, DateTimeFormatter formatter) {
        if (dateTime == null) {
            return null;
        }
        Objects.requireNonNull(formatter, "formatter must not be null");
        return formatter.format(dateTime);
    }

    /**
     * 解析字符串为本地日期时间。
     *
     * @param text 时间文本
     * @param formatter 时间格式
     * @return 本地日期时间
     */
    public static LocalDateTime parse(String text, DateTimeFormatter formatter) {
        Objects.requireNonNull(text, "text must not be null");
        Objects.requireNonNull(formatter, "formatter must not be null");
        // 严格按指定格式解析
        return LocalDateTime.parse(text, formatter);
    }

    /**
     * 按指定格式解析文本中的日期部分。
     *
     * @param text 日期文本
     * @param formatter 日期格式（如 SnailDateFormats.DAY、ISO_DATE）
     * @return 本地日期
     */
    public static LocalDate parseDate(String text, DateTimeFormatter formatter) {
        Objects.requireNonNull(text, "text must not be null");
        Objects.requireNonNull(formatter, "formatter must not be null");
        return LocalDate.parse(text, formatter);
    }

    /**
     * 本地时间按指定时区转为 Instant。
     *
     * @param dateTime 本地时间
     * @param zone 所属时区，为空时使用 UTC
     * @return 对应时刻
     */
    public static Instant toInstant(LocalDateTime dateTime, ZoneId zone) {
        Objects.requireNonNull(dateTime, "dateTime must not be null");
        ZoneId sourceZone = zone == null ? SnailConstants.UTC : zone;
        return dateTime.atZone(sourceZone).toInstant();
    }

    /**
     * Instant 按指定时区转为本地时间。
     *
     * @param instant 时刻
     * @param zone 目标时区，为空时使用 UTC
     * @return 本地时间
     */
    public static LocalDateTime toLocalDateTime(Instant instant, ZoneId zone) {
        Objects.requireNonNull(instant, "instant must not be null");
        ZoneId targetZone = zone == null ? SnailConstants.UTC : zone;
        return LocalDateTime.ofInstant(instant, targetZone);
    }

    /**
     * 计算指定时区某日开始的 Instant（含当日零点）。
     *
     * @param date 日期
     * @param zone 时区，为空时使用 UTC
     * @return 当日零点时刻
     */
    public static Instant startOfDay(LocalDate date, ZoneId zone) {
        Objects.requireNonNull(date, "date must not be null");
        ZoneId targetZone = zone == null ? SnailConstants.UTC : zone;
        return date.atStartOfDay(targetZone).toInstant();
    }

    /**
     * 计算指定时区某日结束前的最大 Instant（次日零点减 1 纳秒）。
     *
     * @param date 日期
     * @param zone 时区，为空时使用 UTC
     * @return 当日结束时刻
     */
    public static Instant endOfDay(LocalDate date, ZoneId zone) {
        Objects.requireNonNull(date, "date must not be null");
        ZoneId targetZone = zone == null ? SnailConstants.UTC : zone;
        // 用次日零点减 1 纳秒表示当日最后一刻，支持精确范围查询
        return date.plusDays(1).atStartOfDay(targetZone).toInstant().minusNanos(1);
    }

    /**
     * 获取 UTC 当日日期。
     *
     * @return UTC 日期
     */
    public static LocalDate todayUtc() {
        return LocalDate.now(SnailConstants.UTC);
    }

    /**
     * 以 ISO 日期时间格式格式化 Instant（带偏移）。
     *
     * @param instant 时刻，可为空
     * @param zone 目标时区，为空时使用 UTC
     * @return ISO 时间字符串
     */
    public static String formatIso(Instant instant, ZoneId zone) {
        return format(instant, zone, SnailDateFormats.ISO_DATE_TIME);
    }
}
