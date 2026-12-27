package com.snail.platform.framework.web.operationlog;

/**
 * 操作日志落库 SPI：framework 只定义契约不建表；由宿主模块提供实现
 * （IAM 默认写 iam_audit_log，event_type=OPERATION）。无实现时切面仅 DEBUG 跳过。
 */
public interface OperationLogSink {

    /**
     * 发布一条操作日志；实现方自行决定存储与容错，切面已兜底异常降级。
     *
     * @param record 日志记录
     */
    void publish(OperationLogRecord record);
}
