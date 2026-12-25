package com.snail.platform.framework.excel;

import java.util.List;

/**
 * 一次成功完成的导入汇总结果；不携带业务行数据，避免框架堆内聚合。
 *
 * <p>{@code totalRows = successRows + failedRows}，其中空行按配置跳过、不计入。{@code truncated} 为 true
 * 表示在达到错误收集上限后仍有额外错误被丢弃，此时 {@code errors} 并非全部错误；失败行仍被计入统计。</p>
 *
 * @param sheetName 实际读取的 Sheet 名称
 * @param sheetIndex 实际读取的 Sheet 索引（0 开始）
 * @param totalRows 参与校验的非空数据行总数（不含表头）
 * @param successRows 全部列转换成功并已回调业务的行数
 * @param failedRows 至少有一个列级错误的行数（未回调业务）
 * @param errorCount 已收集的错误条数，等于 errors 大小
 * @param truncated 是否因错误数上限而截断了错误明细
 * @param errors 已收集错误的不可变列表，按发现顺序
 */
public record ImportResult(String sheetName, int sheetIndex, long totalRows, long successRows, long failedRows,
                           int errorCount, boolean truncated, List<RowError> errors) {

    /**
     * 紧凑构造：校验统计一致性与位置范围，并防御性复制错误列表。
     */
    public ImportResult {
        if (sheetName == null) {
            throw new IllegalArgumentException("sheetName must not be null");
        }
        if (sheetIndex < 0 || totalRows < 0 || successRows < 0 || failedRows < 0) {
            throw new IllegalArgumentException("import statistics must not be negative");
        }
        errors = errors == null ? List.of() : List.copyOf(errors);
        if (errorCount != errors.size()) {
            throw new IllegalArgumentException("errorCount must equal errors.size()");
        }
        if (totalRows != successRows + failedRows) {
            throw new IllegalArgumentException("totalRows must equal successRows + failedRows");
        }
    }
}
