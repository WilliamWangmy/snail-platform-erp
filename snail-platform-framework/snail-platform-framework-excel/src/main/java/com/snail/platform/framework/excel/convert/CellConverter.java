package com.snail.platform.framework.excel.convert;

import com.snail.platform.framework.excel.ExcelColumn;

/**
 * 受控的单元格双向转换器：导入时把原始单元格解码为业务值，导出时把业务值编码为受支持单元格值。
 *
 * <p>转换器只处理值语义，不负责行错误收集、公式策略或权限；失败时必须抛出 {@link CellConversionException}
 * 并只携带安全参数。作为函数式接口时 {@link #format(Object, WriteCellContext)} 默认原样返回，
 * 适合只做导入解码的 lambda。</p>
 *
 * @param <T> 导入解码后的目标类型
 */
@FunctionalInterface
public interface CellConverter<T> {

    /**
     * 解码导入单元格。
     *
     * @param context 单元格原始种类与值、列定义、行号及显式时区等只读上下文
     * @return 解码后的业务值；返回 null 会被框架视为空值并按必填性校验
     * @throws CellConversionException 值不符合目标类型时抛出，框架转为行级错误
     */
    T convert(ReadCellContext context) throws CellConversionException;

    /**
     * 编码导出值；默认原样返回，由导出器按运行时类型做受控写值。
     *
     * @param value 列取值函数返回的原始业务值，可能为 null
     * @param context 列定义、Excel 行号、显式时区与文本解析器
     * @return 受支持的单元格值：String、BigDecimal、整型、浮点型、Boolean、LocalDate/LocalDateTime/LocalTime、
     *         Instant/OffsetDateTime/ZonedDateTime、带显式映射的枚举或 null
     * @throws CellConversionException 值无法编码时抛出，导出器包装为带位置信息的导出异常
     */
    default Object format(Object value, WriteCellContext context) throws CellConversionException {
        return value;
    }
}
