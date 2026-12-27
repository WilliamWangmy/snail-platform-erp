package com.snail.platform.framework.web.operationlog;

/**
 * 操作日志记录载体；由切面组装、经 {@link OperationLogSink} 落库，字段只读。
 *
 * @param module 业务模块标识
 * @param action 动作标识
 * @param targetType 目标类型
 * @param targetId 目标 ID（SpEL 求值失败为 null）
 * @param args 参数摘要 JSON（已掩码并截断）
 * @param operatorAccountId 操作者账号 ID，可空
 * @param operatorName 操作者显示名，可空
 * @param result 结果 SUCCESS/FAILURE
 * @param failureHint 失败提示（异常类名），成功为 null
 * @param elapsedMs 执行耗时毫秒
 * @param traceId 链路追踪 ID
 */
public record OperationLogRecord(
        String module,
        String action,
        String targetType,
        String targetId,
        String args,
        Long operatorAccountId,
        String operatorName,
        String result,
        String failureHint,
        long elapsedMs,
        String traceId) {
}
