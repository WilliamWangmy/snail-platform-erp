package com.snail.platform.framework.core.context;

import com.snail.platform.framework.core.constant.SnailMdcKeys;
import org.slf4j.MDC;

/**
 * 当前线程 traceId 上下文。
 *
 * <p>TraceContext 负责线程内 traceId 与日志 MDC 的同步设置、清理及异步传递捕获/恢复。</p>
 */
public final class TraceContext {

    /** 线程级 traceId 持有器。 */
    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    private TraceContext() {
    }

    /**
     * 获取当前线程 traceId。
     *
     * @return traceId，未设置时为 null
     */
    public static String get() {
        return CURRENT.get();
    }

    /**
     * 设置当前线程 traceId，并同步写入日志 MDC。
     *
     * @param traceId traceId，空白时执行清理
     */
    public static void set(String traceId) {
        // 空白值按清理处理，避免写入无效追踪标识
        if (traceId == null || traceId.isBlank()) {
            clear();
            return;
        }
        // 写入线程上下文
        CURRENT.set(traceId);
        // 同步写入 MDC 供日志模板读取
        MDC.put(SnailMdcKeys.TRACE_ID, traceId);
    }

    /**
     * 清理当前线程 traceId 与 MDC，防止线程复用串号。
     */
    public static void clear() {
        CURRENT.remove();
        MDC.remove(SnailMdcKeys.TRACE_ID);
    }

    /**
     * 捕获当前线程 traceId 快照，供异步线程显式传递。
     *
     * @return traceId，未设置时为 null
     */
    public static String capture() {
        return get();
    }

    /**
     * 在目标线程恢复 traceId 快照；使用方应在任务结束后调用 {@link #clear()}。
     *
     * @param traceId 捕获的 traceId，可为空
     */
    public static void restore(String traceId) {
        // 空快照表示目标线程原本无 traceId，直接清理
        if (traceId == null || traceId.isBlank()) {
            clear();
            return;
        }
        // 恢复线程上下文与 MDC
        set(traceId);
    }
}
