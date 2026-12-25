package com.snail.platform.framework.excel;

import cn.idev.excel.write.handler.SheetWriteHandler;
import cn.idev.excel.write.handler.context.SheetWriteHandlerContext;

import java.util.List;

/**
 * 在 Sheet 创建完成后按声明列宽设置列宽，避免按内容自适应造成全量扫描或引擎默认宽度。
 */
final class ColumnWidthHandler implements SheetWriteHandler {

    /** 按列顺序排列的声明宽度（Excel 字符宽度单位）；0 表示该列使用默认宽度。 */
    private final int[] widths;

    /**
     * @param columns 当前 Sheet 的声明列
     */
    ColumnWidthHandler(List<ExcelColumn<?>> columns) {
        this.widths = new int[columns.size()];
        for (int i = 0; i < widths.length; i++) {
            Integer width = columns.get(i).width();
            widths[i] = width == null ? 0 : width;
        }
    }

    /**
     * 在 Sheet 创建完成时设置固定列宽，Excel 列宽上限 255 字符。
     *
     * @param context FastExcel 写入上下文
     */
    @Override
    public void afterSheetCreate(SheetWriteHandlerContext context) {
        var sheet = context.getWriteSheetHolder().getSheet();
        if (sheet == null) {
            return;
        }
        for (int i = 0; i < widths.length; i++) {
            if (widths[i] > 0) {
                sheet.setColumnWidth(i, Math.min(widths[i], 255) * 256);
            }
        }
    }
}
