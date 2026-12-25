package com.snail.platform.framework.excel;

/**
 * 导入表头中出现未声明列时的处理策略。
 */
public enum UnknownColumnPolicy {
    /** 默认：结构错误，立即终止且不提交任何数据行。 */
    FAIL,
    /** 忽略未声明列，仅校验已声明列。 */
    IGNORE
}
