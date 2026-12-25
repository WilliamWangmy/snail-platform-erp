package com.snail.platform.framework.excel;

/**
 * 导入时公式单元格的读取策略。框架绝不计算公式或执行外部表达式。
 */
public enum FormulaCellPolicy {
    /** 默认：只接受文档中已缓存的公式结果；没有缓存值时报行级错误，缓存结果可能过期须由业务确认。 */
    CACHED_VALUE,
    /** 任何带公式的单元格都报行级错误，不读取缓存值，最严格。 */
    REJECT
}
