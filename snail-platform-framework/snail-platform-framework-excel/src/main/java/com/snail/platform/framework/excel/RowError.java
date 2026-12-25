package com.snail.platform.framework.excel;

import java.util.List;
import java.util.Objects;

/**
 * 一条可定位的行级导入或数据错误，使用稳定错误码与消息 key 而非拼接后的文案。
 *
 * <p>{@code args} 只包含类型简单名、单元格种类、长度上限等安全参数，不包含用户输入原文、公式文本或整行数据。
 * {@code rowNumber} 是 Excel 1 开始的行号；{@code columnIndex} 是 Excel 0 开始的列索引，行级无列错误时为 null。</p>
 *
 * @param sheetName 发生错误的 Sheet 名称（来自文件元数据）
 * @param sheetIndex 发生错误的 Sheet 索引（0 开始）
 * @param rowNumber Excel 行号（1 开始）
 * @param columnId 命中的声明列标识；未知列或行级错误为 null
 * @param columnIndex Excel 列索引（0 开始）；无法定位到列为 null
 * @param errorCode 稳定错误码文本
 * @param messageKey 消息资源 key
 * @param args 安全消息参数，不可变列表
 */
public record RowError(String sheetName, int sheetIndex, int rowNumber, String columnId, Integer columnIndex,
                       String errorCode, String messageKey, List<Object> args) {

    /**
     * 紧凑构造：校验位置与错误码并防御性复制安全参数。
     */
    public RowError {
        Objects.requireNonNull(sheetName, "sheetName must not be null");
        if (sheetIndex < 0) {
            throw new IllegalArgumentException("sheetIndex must not be negative");
        }
        if (rowNumber < 1) {
            throw new IllegalArgumentException("rowNumber must be positive");
        }
        if (columnIndex != null && columnIndex < 0) {
            throw new IllegalArgumentException("columnIndex must not be negative");
        }
        if (errorCode == null || errorCode.isBlank()) {
            throw new IllegalArgumentException("errorCode must not be blank");
        }
        if (messageKey == null || messageKey.isBlank()) {
            throw new IllegalArgumentException("messageKey must not be blank");
        }
        args = args == null ? List.of() : List.copyOf(args);
    }
}
