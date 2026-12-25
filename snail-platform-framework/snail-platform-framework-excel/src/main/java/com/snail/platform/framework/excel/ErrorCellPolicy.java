package com.snail.platform.framework.excel;

/**
 * 导入时 Excel 错误单元格（如 #DIV/0!、#N/A）的处理策略。
 */
public enum ErrorCellPolicy {
    /** 默认：报行级错误并拒绝该行。 */
    REJECT,
    /** 把错误单元格视为空值；若列必填仍会报必填缺失。 */
    AS_BLANK
}
