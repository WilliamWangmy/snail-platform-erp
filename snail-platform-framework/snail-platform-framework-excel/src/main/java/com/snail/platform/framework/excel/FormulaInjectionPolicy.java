package com.snail.platform.framework.excel;

/**
 * 导出字符串单元格时对公式危险前缀（=、+、-、@、制表符、回车、换行）的处理策略。
 *
 * <p>框架始终把字符串写成 OOXML 文本单元格，不把不可信字符串写成公式；本策略在此之上再做前缀文本化。</p>
 */
public enum FormulaInjectionPolicy {
    /** 默认：在危险字符串前添加单引号使其保持纯文本语义。 */
    ESCAPE,
    /** 遇到危险字符串直接以导出失败终止，适合数据必须原样输出的场景。 */
    REJECT
}
