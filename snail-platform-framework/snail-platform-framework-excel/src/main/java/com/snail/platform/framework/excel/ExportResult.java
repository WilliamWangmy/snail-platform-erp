package com.snail.platform.framework.excel;

import java.util.List;

/**
 * 一次成功导出任务的汇总结果，仅含元数据，不含行数据。
 *
 * @param sheetNames 实际写出的 Sheet 名称顺序列表
 * @param totalRows 写出的数据行总数（不含表头）
 */
public record ExportResult(List<String> sheetNames, long totalRows) {

    /**
     * 紧凑构造：防御性复制并校验非负。
     */
    public ExportResult {
        if (sheetNames == null) {
            throw new IllegalArgumentException("sheetNames must not be null");
        }
        sheetNames = List.copyOf(sheetNames);
        if (totalRows < 0) {
            throw new IllegalArgumentException("totalRows must not be negative");
        }
    }
}
