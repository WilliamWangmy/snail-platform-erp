package com.snail.platform.framework.observability.trace;

import com.snail.platform.framework.core.context.ContextSnapshotProvider;
import com.snail.platform.framework.core.context.TraceContext;

/**
 * core 上下文传播的 traceId 提供者：只捕获与恢复 core 的 traceId，不新建线程本地存储。
 *
 * <p>边界：官方 Span 的跨线程传播由官方追踪组件负责；启用官方追踪时，应先通过
 * {@link SnailTraceBridge#syncToCore()} 让 core 持有同一 traceId，再使用框架的上下文传播。</p>
 */
public final class TraceContextSnapshotProvider implements ContextSnapshotProvider {

    /** 提供者在上下文传播链中的稳定名称。 */
    @Override
    public String name() {
        return "traceContext";
    }

    /** 捕获当前线程的 core traceId 快照；没有值时返回 null。 */
    @Override
    public Object capture() {
        return TraceContext.capture();
    }

    /** 恢复快照；非字符串快照按无上下文清理，避免类型不符时残留旧 traceId。 */
    @Override
    public void restore(Object snapshot) {
        TraceContext.restore(snapshot instanceof String traceId ? traceId : null);
    }

    /** 清理当前线程的 core traceId 与对应 MDC 字段。 */
    @Override
    public void clear() {
        TraceContext.clear();
    }
}
