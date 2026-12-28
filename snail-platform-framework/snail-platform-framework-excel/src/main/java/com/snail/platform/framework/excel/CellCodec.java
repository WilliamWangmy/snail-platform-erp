package com.snail.platform.framework.excel;

import com.snail.platform.framework.excel.convert.CellConversionException;
import com.snail.platform.framework.excel.convert.CellConverter;
import com.snail.platform.framework.excel.convert.ReadCellContext;
import com.snail.platform.framework.excel.convert.WriteCellContext;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Set;

/**
 * 导入导出共用的受控值编解码器，不依赖 JVM 默认时区、区域或浮点中间值处理金额。
 *
 * <p>内置规则：金额与整数从数值原始十进制文本解析；日期文本使用固定 ISO 格式；Excel 序列日期按工作簿的
 * 1900/1904 标志显式换算；带时区需求的值只接受带偏移的 ISO 文本，不对数值序列日期猜时区。</p>
 */
final class CellCodec {

    /** 一整天对应的纳秒数，用于序列日期小数部分换算。 */
    private static final BigDecimal NANOS_PER_DAY = BigDecimal.valueOf(86_400_000_000_000L);
    /** 1900 日期系统可表示的最大序列号（9999-12-31）。 */
    private static final long MAX_1900_SERIAL = 2_958_465L;
    /** Excel 1900 日期系统虚构的 1900-02-29 序列号，遇到必须拒绝而不是映射到 1900-03-01。 */
    private static final long FAKE_1900_LEAP_DAY_SERIAL = 60L;
    /** 读取引擎把错误单元格映射为文本，这里按固定错误字面量集合识别并套用错误单元格策略。 */
    private static final Set<String> ERROR_LITERALS = Set.of(
            "#NULL!", "#DIV/0!", "#VALUE!", "#REF!", "#NAME?", "#NUM!", "#N/A", "#GETTING_DATA",
            "#SPILL!", "#CALC!", "#FIELD!", "#BLOCKED!", "#UNKNOWN!", "#CONNECT!", "#BUSY!", "#EXTERNAL!");

    /** 工具类不允许实例化。 */
    private CellCodec() {
    }

    /**
     * 判断文本是否为 Excel 固定错误字面量。
     *
     * @param text 单元格文本
     * @return 是否为错误值
     */
    static boolean isErrorLiteral(String text) {
        return text != null && ERROR_LITERALS.contains(text);
    }

    /**
     * 解码导入单元格，自定义转换器优先，否则按列声明类型走内置规则。
     *
     * @param column 列定义
     * @param context 单元格只读上下文
     * @param enumLookup 该列枚举映射的可接受文本查表，非枚举列可为 null
     * @return 解码后的业务值，空单元格返回 null
     * @throws CellConversionException 无法按声明类型转换时抛出
     */
    static Object decode(ExcelColumn<?> column, ReadCellContext context, Map<String, Object> enumLookup) {
        CellConverter<?> converter = column.converter();
        if (converter != null) {
            return convertWith(converter, context);
        }
        Class<?> target = column.valueType();
        if (column.enumMapping() != null) {
            return decodeEnum(column, context, enumLookup);
        }
        if (context.cellKind() == ExcelCellKind.BLANK) {
            return null;
        }
        if (target == String.class) {
            return decodeString(context, column.trim());
        }
        if (target == Object.class) {
            return decodeNatural(context, column.trim());
        }
        if (target == BigDecimal.class) {
            return toDecimal(context, column.trim(), "BigDecimal");
        }
        if (target == BigInteger.class || target == Long.class || target == Integer.class
                || target == Short.class || target == Byte.class) {
            BigDecimal decimal = toDecimal(context, column.trim(), target.getSimpleName());
            return toIntegral(decimal, target);
        }
        if (target == Boolean.class || target == boolean.class) {
            return decodeBoolean(context, column.trim());
        }
        if (target == LocalDate.class) {
            return decodeLocalDate(context, column.trim());
        }
        if (target == LocalDateTime.class) {
            return decodeLocalDateTime(context, column.trim());
        }
        if (target == LocalTime.class) {
            return decodeLocalTime(context, column.trim());
        }
        if (target == Instant.class) {
            return decodeInstant(context, column.trim());
        }
        if (target == OffsetDateTime.class) {
            return decodeOffsetDateTime(context, column.trim());
        }
        if (target == ZonedDateTime.class) {
            return decodeZonedDateTime(context, column.trim());
        }
        if (target == Double.class || target == double.class) {
            return decodeDouble(context, column.trim());
        }
        if (target == Float.class || target == float.class) {
            return decodeFloat(context, column.trim());
        }
        throw new CellConversionException(ExcelRowErrorCode.UNSUPPORTED_TYPE, target.getSimpleName());
    }

    /**
     * 调用自定义转换器并统一把转换器内部未受控异常收敛为行级转换失败。
     *
     * @param converter 自定义转换器
     * @param context 单元格上下文
     * @return 转换结果
     */
    @SuppressWarnings("unchecked")
    private static Object convertWith(CellConverter<?> converter, ReadCellContext context) {
        try {
            return ((CellConverter<Object>) converter).convert(context);
        } catch (CellConversionException e) {
            throw e;
        } catch (RuntimeException e) {
            // 业务转换器内部异常不携带原文，改为安全类型参数并保留 cause 便于诊断
            throw new CellConversionException(ExcelRowErrorCode.CONVERSION_FAILED, e,
                    context.column().valueType().getSimpleName());
        }
    }

    /**
     * 解码枚举列：只接受显式映射查表中的文本，不按枚举名猜测。
     *
     * @param column 声明了枚举映射的列
     * @param context 单元格上下文
     * @param enumLookup 映射查表
     * @return 枚举常量
     */
    private static Object decodeEnum(ExcelColumn<?> column, ReadCellContext context, Map<String, Object> enumLookup) {
        EnumMapping<?> mapping = column.enumMapping();
        if (mapping == null) {
            throw new CellConversionException(ExcelRowErrorCode.ENUM_MAPPING_MISSING,
                    column.valueType().getSimpleName());
        }
        if (context.cellKind() == ExcelCellKind.BLANK) {
            return null;
        }
        if (context.cellKind() != ExcelCellKind.STRING || enumLookup == null) {
            throw new CellConversionException(ExcelRowErrorCode.ENUM_NOT_MAPPED, mapping.enumType().getSimpleName());
        }
        String text = column.trim() ? context.textValue().strip() : context.textValue();
        Object matched = enumLookup.get(text);
        if (matched == null) {
            throw new CellConversionException(ExcelRowErrorCode.ENUM_NOT_MAPPED, mapping.enumType().getSimpleName());
        }
        return matched;
    }

    /**
     * 把字符串目标解码为文本；非文本单元格按原始十进制/布尔规范文本转换，不经过 double 或区域格式。
     *
     * @param context 单元格上下文
     * @param trim 是否裁剪字符串
     * @return 文本值
     */
    private static String decodeString(ReadCellContext context, boolean trim) {
        String text;
        if (context.cellKind() == ExcelCellKind.STRING) {
            text = context.textValue();
        } else if (context.cellKind() == ExcelCellKind.NUMBER) {
            text = context.numberValue().toPlainString();
        } else {
            text = Boolean.toString(context.booleanValue());
        }
        return trim ? text.strip() : text;
    }

    /**
     * 未声明具体类型时返回自然值：文本、精确 BigDecimal 或 Boolean。
     *
     * @param context 单元格上下文
     * @param trim 文本是否裁剪
     * @return 自然值
     */
    private static Object decodeNatural(ReadCellContext context, boolean trim) {
        return switch (context.cellKind()) {
            case STRING -> trim ? context.textValue().strip() : context.textValue();
            case NUMBER -> context.numberValue();
            case BOOLEAN -> context.booleanValue();
            case BLANK -> null;
        };
    }

    /**
     * 从数值原始十进制值或文本精确解析 BigDecimal，文本解析严格遵守列裁剪策略。
     *
     * @param context 单元格上下文
     * @param trim 是否先裁剪文本
     * @param targetName 目标类型简单名，作为安全错误参数
     * @return 精确十进制值
     */
    private static BigDecimal toDecimal(ReadCellContext context, boolean trim, String targetName) {
        try {
            if (context.cellKind() == ExcelCellKind.NUMBER) {
                return context.numberValue();
            }
            if (context.cellKind() == ExcelCellKind.STRING) {
                String text = trim ? context.textValue().strip() : context.textValue();
                return new BigDecimal(text);
            }
        } catch (NumberFormatException | NullPointerException e) {
            throw new CellConversionException(ExcelRowErrorCode.INVALID_NUMBER, e, targetName,
                    context.cellKind().name());
        }
        throw new CellConversionException(ExcelRowErrorCode.INVALID_NUMBER, targetName, context.cellKind().name());
    }

    /**
     * 把精确十进制值转为整型，拒绝小数部分与溢出，不做隐式取整。
     *
     * @param decimal 精确十进制值
     * @param target 目标整型
     * @return 目标整型值
     */
    private static Object toIntegral(BigDecimal decimal, Class<?> target) {
        String name = target.getSimpleName();
        // 先按十进制指数/位数拒绝超大数值，避免 toBigIntegerExact 为 1E+1000000000 物化巨型 BigInteger。
        if (decimal.signum() != 0 && (long) decimal.precision() - (long) decimal.scale() > 309) {
            throw new CellConversionException(ExcelRowErrorCode.INVALID_INTEGER, name, "RANGE");
        }
        BigDecimal normalized = decimal.stripTrailingZeros();
        if (normalized.scale() > 0) {
            throw new CellConversionException(ExcelRowErrorCode.INVALID_INTEGER, name, "FRACTION");
        }
        try {
            BigInteger integer = normalized.toBigIntegerExact();
            if (target == BigInteger.class) {
                return integer;
            }
            if (target == Byte.class) {
                return integer.byteValueExact();
            }
            if (target == Short.class) {
                return integer.shortValueExact();
            }
            if (target == Integer.class) {
                return integer.intValueExact();
            }
            return integer.longValueExact();
        } catch (ArithmeticException e) {
            throw new CellConversionException(ExcelRowErrorCode.INVALID_INTEGER, e, name, "RANGE");
        }
    }

    /**
     * 解码布尔值：仅接受布尔单元格或文本 true/false，不对 0/1 或其它词做猜测。
     *
     * @param context 单元格上下文
     * @param trim 是否先裁剪文本
     * @return 布尔值
     */
    private static Boolean decodeBoolean(ReadCellContext context, boolean trim) {
        if (context.cellKind() == ExcelCellKind.BOOLEAN) {
            return context.booleanValue();
        }
        if (context.cellKind() == ExcelCellKind.STRING) {
            String text = trim ? context.textValue().strip() : context.textValue();
            if ("true".equalsIgnoreCase(text)) {
                return Boolean.TRUE;
            }
            if ("false".equalsIgnoreCase(text)) {
                return Boolean.FALSE;
            }
        }
        throw new CellConversionException(ExcelRowErrorCode.INVALID_BOOLEAN, context.cellKind().name());
    }

    /**
     * 取可用于文本解析的字符串，非字符串或空文本返回 null 以便统一报日期错误。
     *
     * @param context 单元格上下文
     * @param trim 是否裁剪
     * @return 待解析文本或 null
     */
    private static String parseText(ReadCellContext context, boolean trim) {
        if (context.cellKind() != ExcelCellKind.STRING) {
            return null;
        }
        return trim ? context.textValue().strip() : context.textValue();
    }

    /**
     * 解码 LocalDate：数值按序列日期日期部分，文本按 ISO_LOCAL_DATE。
     *
     * @param context 单元格上下文
     * @param trim 文本是否裁剪
     * @return 本地日期
     */
    private static LocalDate decodeLocalDate(ReadCellContext context, boolean trim) {
        if (context.cellKind() == ExcelCellKind.NUMBER) {
            return serialToDateTime(context, "LocalDate").toLocalDate();
        }
        String text = parseText(context, trim);
        try {
            if (text == null) {
                throw new DateTimeParseException("not text", "", 0);
            }
            return LocalDate.parse(text, DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException e) {
            throw new CellConversionException(ExcelRowErrorCode.INVALID_DATE, e, "LocalDate", context.cellKind().name());
        }
    }

    /**
     * 解码 LocalDateTime：数值按 1900/1904 序列日期换算并四舍五入到纳秒，文本按 ISO_LOCAL_DATE_TIME。
     *
     * @param context 单元格上下文
     * @param trim 文本是否裁剪
     * @return 本地日期时间
     */
    private static LocalDateTime decodeLocalDateTime(ReadCellContext context, boolean trim) {
        if (context.cellKind() == ExcelCellKind.NUMBER) {
            return serialToDateTime(context, "LocalDateTime");
        }
        String text = parseText(context, trim);
        try {
            if (text == null) {
                throw new DateTimeParseException("not text", "", 0);
            }
            return LocalDateTime.parse(text, DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        } catch (DateTimeParseException e) {
            throw new CellConversionException(ExcelRowErrorCode.INVALID_DATE, e, "LocalDateTime",
                    context.cellKind().name());
        }
    }

    /**
     * 解码 LocalTime：数值取序列日期小数部分的一天内时间，文本按 ISO_LOCAL_TIME。
     *
     * @param context 单元格上下文
     * @param trim 文本是否裁剪
     * @return 本地时间
     */
    private static LocalTime decodeLocalTime(ReadCellContext context, boolean trim) {
        if (context.cellKind() == ExcelCellKind.NUMBER) {
            BigDecimal serial = context.numberValue();
            if (serial.signum() < 0) {
                throw new CellConversionException(ExcelRowErrorCode.INVALID_DATE, "LocalTime", "SERIAL");
            }
            long nanos = serial.remainder(BigDecimal.ONE).multiply(NANOS_PER_DAY)
                    .setScale(0, RoundingMode.HALF_UP).longValueExact();
            // 四舍五入进位到完整一天时视为次日零点，仅保留一天内时间语义
            return LocalTime.ofNanoOfDay(nanos >= 86_400_000_000_000L ? 0L : nanos);
        }
        String text = parseText(context, trim);
        try {
            if (text == null) {
                throw new DateTimeParseException("not text", "", 0);
            }
            return LocalTime.parse(text, DateTimeFormatter.ISO_LOCAL_TIME);
        } catch (DateTimeParseException e) {
            throw new CellConversionException(ExcelRowErrorCode.INVALID_DATE, e, "LocalTime", context.cellKind().name());
        }
    }

    /**
     * 把带偏移 ISO 文本解析为 OffsetDateTime；数值序列日期没有时区信息，明确拒绝而不是猜时区。
     *
     * @param context 单元格上下文
     * @param trim 是否裁剪
     * @return 带偏移日期时间
     */
    private static OffsetDateTime decodeOffsetDateTime(ReadCellContext context, boolean trim) {
        String text = parseText(context, trim);
        try {
            if (text == null) {
                throw new DateTimeParseException("not text", "", 0);
            }
            return OffsetDateTime.parse(text, DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        } catch (DateTimeParseException e) {
            throw new CellConversionException(ExcelRowErrorCode.INVALID_DATE, e, "OffsetDateTime",
                    context.cellKind().name());
        }
    }

    /**
     * 解析即时时刻：只接受带显式偏移或 Z 的 ISO 文本，数值单元格一律拒绝。
     *
     * @param context 单元格上下文
     * @param trim 是否裁剪
     * @return UTC 瞬时
     */
    private static Instant decodeInstant(ReadCellContext context, boolean trim) {
        String text = parseText(context, trim);
        try {
            if (text == null) {
                throw new DateTimeParseException("not text", "", 0);
            }
            return OffsetDateTime.parse(text, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant();
        } catch (DateTimeParseException e) {
            throw new CellConversionException(ExcelRowErrorCode.INVALID_DATE, e, "Instant", context.cellKind().name());
        }
    }

    /**
     * 解析带时区的日期时间文本；偏移文本按偏移作为时区，不依赖 JVM 默认时区。
     *
     * @param context 单元格上下文
     * @param trim 是否裁剪
     * @return 带时区日期时间
     */
    private static ZonedDateTime decodeZonedDateTime(ReadCellContext context, boolean trim) {
        String text = parseText(context, trim);
        try {
            if (text == null) {
                throw new DateTimeParseException("not text", "", 0);
            }
            return OffsetDateTime.parse(text, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toZonedDateTime();
        } catch (DateTimeParseException e) {
            throw new CellConversionException(ExcelRowErrorCode.INVALID_DATE, e, "ZonedDateTime",
                    context.cellKind().name());
        }
    }

    /**
     * 解码 Double：拒绝 NaN/Infinity，数值或文本均可。
     *
     * @param context 单元格上下文
     * @param trim 文本是否裁剪
     * @return Double 值
     */
    private static Double decodeDouble(ReadCellContext context, boolean trim) {
        double value;
        try {
            if (context.cellKind() == ExcelCellKind.NUMBER) {
                value = context.numberValue().doubleValue();
            } else if (context.cellKind() == ExcelCellKind.STRING) {
                value = Double.parseDouble(trim ? context.textValue().strip() : context.textValue());
            } else {
                throw new NumberFormatException("not number");
            }
        } catch (NumberFormatException e) {
            throw new CellConversionException(ExcelRowErrorCode.INVALID_NUMBER, e, "Double", context.cellKind().name());
        }
        if (!Double.isFinite(value)) {
            throw new CellConversionException(ExcelRowErrorCode.INVALID_NUMBER, "Double", "NON_FINITE");
        }
        return value;
    }

    /**
     * 解码 Float：拒绝 NaN/Infinity，数值或文本均可。
     *
     * @param context 单元格上下文
     * @param trim 文本是否裁剪
     * @return Float 值
     */
    private static Float decodeFloat(ReadCellContext context, boolean trim) {
        float value;
        try {
            if (context.cellKind() == ExcelCellKind.NUMBER) {
                value = context.numberValue().floatValue();
            } else if (context.cellKind() == ExcelCellKind.STRING) {
                value = Float.parseFloat(trim ? context.textValue().strip() : context.textValue());
            } else {
                throw new NumberFormatException("not number");
            }
        } catch (NumberFormatException e) {
            throw new CellConversionException(ExcelRowErrorCode.INVALID_NUMBER, e, "Float", context.cellKind().name());
        }
        if (!Float.isFinite(value)) {
            throw new CellConversionException(ExcelRowErrorCode.INVALID_NUMBER, "Float", "NON_FINITE");
        }
        return value;
    }

    /**
     * 把数值单元格的 Excel 序列日期显式换算为本地日期时间，独立于 JVM 默认时区。
     *
     * <p>1900 系统：序列 1 对应 1900-01-01；序列 60 为 Excel 虚构闰日必须拒绝；
     * 1..59 用 1899-12-31 为基准，61 及以上用 1899-12-30 为基准。1904 系统以 1904-01-01 为序列 0。</p>
     *
     * @param context 数值单元格上下文（含工作簿 1904 标志）
     * @param targetName 目标类型简单名
     * @return 换算后的本地日期时间
     */
    private static LocalDateTime serialToDateTime(ReadCellContext context, String targetName) {
        BigDecimal serial = context.numberValue();
        if (serial.signum() < 0) {
            throw new CellConversionException(ExcelRowErrorCode.INVALID_DATE, targetName, "SERIAL");
        }
        try {
            BigDecimal whole = serial.setScale(0, RoundingMode.FLOOR);
            BigDecimal fraction = serial.subtract(whole);
            long days = whole.longValueExact();
            LocalDate date;
            if (context.date1904()) {
                date = LocalDate.of(1904, 1, 1).plusDays(days);
            } else {
                if (days < 1 || days > MAX_1900_SERIAL || days == FAKE_1900_LEAP_DAY_SERIAL) {
                    throw new CellConversionException(ExcelRowErrorCode.INVALID_DATE, targetName, "SERIAL");
                }
                LocalDate epoch = days < FAKE_1900_LEAP_DAY_SERIAL
                        ? LocalDate.of(1899, 12, 31) : LocalDate.of(1899, 12, 30);
                date = epoch.plusDays(days);
            }
            long nanos = fraction.multiply(NANOS_PER_DAY).setScale(0, RoundingMode.HALF_UP).longValueExact();
            if (nanos >= 86_400_000_000_000L) {
                // 舍入进位到次日时同步调整日期，避免 LocalDateTime 超出有效时间范围
                nanos -= 86_400_000_000_000L;
                date = date.plusDays(1);
            }
            return date.atStartOfDay().plusNanos(nanos);
        } catch (ArithmeticException | DateTimeException e) {
            throw new CellConversionException(ExcelRowErrorCode.INVALID_DATE, e, targetName, "SERIAL");
        }
    }

    /**
     * 编码导出值：自定义转换器优先，其次按运行时类型做受控转换，不支持的 Java 类型明确失败。
     *
     * <p>日期时间写成固定 ISO 文本，瞬时类型按显式 zoneId 输出带偏移文本，避免引擎或 JVM 默认时区/格式介入。
     * BigDecimal 与超出 double 精确表示范围的整数写成精确文本，防止静默丢精度。</p>
     *
     * @param column 列定义
     * @param raw 列取值函数返回的业务值
     * @param context 导出上下文
     * @return 受支持的单元格值（String、BigDecimal/整型/浮点/Boolean 或 null）
     * @throws CellConversionException 值类型不支持、枚举未映射或非有限浮点值时抛出
     */
    static Object encode(ExcelColumn<?> column, Object raw, WriteCellContext context) {
        Object value = raw;
        CellConverter<?> converter = column.converter();
        if (converter != null) {
            value = formatWith(converter, raw, context);
        }
        if (value == null) {
            return null;
        }
        if (value instanceof String text) {
            return text;
        }
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof BigDecimal decimal) {
            return fitsNumeric(decimal) ? decimal : decimal.toString();
        }
        if (value instanceof BigInteger integer) {
            return encodeBigInteger(integer);
        }
        if (value instanceof Byte || value instanceof Short || value instanceof Integer) {
            return value;
        }
        if (value instanceof Long longValue) {
            return fitsNumeric(BigDecimal.valueOf(longValue)) ? longValue : Long.toString(longValue);
        }
        if (value instanceof Float floatValue) {
            if (!Float.isFinite(floatValue)) {
                throw new CellConversionException(ExcelRowErrorCode.INVALID_NUMBER, "Float", "NON_FINITE");
            }
            return floatValue;
        }
        if (value instanceof Double doubleValue) {
            if (!Double.isFinite(doubleValue)) {
                throw new CellConversionException(ExcelRowErrorCode.INVALID_NUMBER, "Double", "NON_FINITE");
            }
            return doubleValue;
        }
        if (value instanceof LocalDate date) {
            return DateTimeFormatter.ISO_LOCAL_DATE.format(date);
        }
        if (value instanceof LocalDateTime dateTime) {
            return DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(dateTime);
        }
        if (value instanceof LocalTime time) {
            return DateTimeFormatter.ISO_LOCAL_TIME.format(time);
        }
        if (value instanceof Instant instant) {
            return DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(instant.atZone(context.zoneId()));
        }
        if (value instanceof OffsetDateTime offsetDateTime) {
            return DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(offsetDateTime.atZoneSameInstant(context.zoneId()));
        }
        if (value instanceof ZonedDateTime zonedDateTime) {
            return DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(zonedDateTime.withZoneSameInstant(context.zoneId()));
        }
        if (value instanceof Enum<?> enumValue) {
            return encodeEnum(column, enumValue, context);
        }
        throw new CellConversionException(ExcelRowErrorCode.UNSUPPORTED_TYPE, value.getClass().getSimpleName());
    }

    /**
     * 调用自定义导出编码器并收敛其未受控异常。
     *
     * @param converter 自定义转换器
     * @param raw 原始业务值
     * @param context 导出上下文
     * @return 编码结果
     */
    private static Object formatWith(CellConverter<?> converter, Object raw, WriteCellContext context) {
        try {
            return converter.format(raw, context);
        } catch (CellConversionException e) {
            throw e;
        } catch (RuntimeException e) {
            throw new CellConversionException(ExcelRowErrorCode.CONVERSION_FAILED, e,
                    context.column().valueType().getSimpleName());
        }
    }

    /**
     * 超出 long 范围的 BigInteger 以十进制文本写出，避免 double 精度损失。
     *
     * @param integer 大整数
     * @return 受支持的数值或文本
     */
    private static Object encodeBigInteger(BigInteger integer) {
        try {
            long value = integer.longValueExact();
            return fitsNumeric(BigDecimal.valueOf(value)) ? value : Long.toString(value);
        } catch (ArithmeticException e) {
            // 超出 long 的整数无法由 Excel 数值（IEEE double）精确表示，转为十进制文本保真
            return integer.toString();
        }
    }

    /**
     * 判断十进制值经 double 写出后能否在十进制意义下精确还原，避免金额/大整数静默丢精度。
     *
     * @param value 精确十进制值
     * @return true 表示可作为 Excel 数值写出而不丢十进制精度
     */
    private static boolean fitsNumeric(BigDecimal value) {
        double asDouble = value.doubleValue();
        if (!Double.isFinite(asDouble)) {
            return false;
        }
        return new BigDecimal(Double.toString(asDouble)).compareTo(value) == 0;
    }

    /**
     * 枚举值按显式映射输出显示文本，没有映射或未配置常量时明确失败。
     *
     * @param column 列定义
     * @param enumValue 枚举值
     * @param context 导出上下文（提供文本解析器）
     * @return 显示文本
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String encodeEnum(ExcelColumn<?> column, Enum<?> enumValue, WriteCellContext context) {
        EnumMapping mapping = column.enumMapping();
        if (mapping == null || mapping.enumType() != enumValue.getDeclaringClass()) {
            throw new CellConversionException(ExcelRowErrorCode.ENUM_MAPPING_MISSING,
                    enumValue.getDeclaringClass().getSimpleName());
        }
        String label = mapping.labelOf(enumValue, context.textResolver());
        if (label == null) {
            throw new CellConversionException(ExcelRowErrorCode.ENUM_NOT_MAPPED,
                    enumValue.getDeclaringClass().getSimpleName());
        }
        return label;
    }

    /**
     * 格式化带时区的瞬时值供测试或其它内部调用；当前仅使用显式 zoneId，不读取默认时区。
     *
     * @param instant 瞬时
     * @param zoneId 显式时区
     * @return ISO 偏移日期时间文本
     */
    static String formatInstant(Instant instant, ZoneId zoneId) {
        return DateTimeFormatter.ISO_OFFSET_DATE_TIME.format(instant.atZone(zoneId));
    }
}
