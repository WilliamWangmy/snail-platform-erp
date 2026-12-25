package com.snail.platform.framework.excel;

/**
 * 单次导入导出任务的协作式超时与取消检查器。
 *
 * <p>只使用相对纳秒计时，不读取系统时钟或时区；超时与取消在行、分页、流复制与 ZIP 预检的检查点生效，
 * 不是抢占式中断。</p>
 */
final class TaskGuard {

    /** 调用方取消信号。 */
    private final CancellationToken cancellationToken;
    /** 任务截止的单调纳秒时间点。 */
    private final long deadlineNanos;

    /**
     * @param cancellationToken 取消信号
     * @param limits 资源上限（提供超时值）
     */
    TaskGuard(CancellationToken cancellationToken, ExcelLimits limits) {
        this.cancellationToken = cancellationToken;
        this.deadlineNanos = System.nanoTime() + limits.timeout().toNanos();
    }

    /**
     * 在检查点判断是否取消或超时，命中则抛出可识别异常终止任务。
     *
     * @throws ExcelImportException 作为通用任务异常载体；导出/导入入口会转换为对应子类
     */
    void checkpoint() {
        if (cancellationToken.isCancelled()) {
            throw new TaskAbortedException(ExcelErrorCode.CANCELLED);
        }
        if (System.nanoTime() - deadlineNanos > 0) {
            throw new TaskAbortedException(ExcelErrorCode.TIMEOUT);
        }
    }

    /**
     * 内部非受检中止信号，便于检查点穿透 FastExcel 监听器而不被误归类为引擎故障；
     * 由公开入口统一转换为带错误码的导入/导出异常。
     */
    static final class TaskAbortedException extends RuntimeException {

        /** 中止原因错误码（CANCELLED 或 TIMEOUT）。 */
        private final ExcelErrorCode errorCode;

        /**
         * @param errorCode 中止原因错误码
         */
        TaskAbortedException(ExcelErrorCode errorCode) {
            super(errorCode.code(), null, false, false);
            this.errorCode = errorCode;
        }

        /**
         * @return 中止原因错误码
         */
        ExcelErrorCode errorCode() {
            return errorCode;
        }
    }
}
