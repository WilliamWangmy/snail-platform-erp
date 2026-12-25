package com.snail.platform.framework.cache.internal;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 可后接观测出口的分发器；事务提交后的独立线程也能安全读取出口快照。
 */
public final class CacheMetricsDispatcher implements CacheMetrics {

    /** 已安装出口，写少读多，使用写时复制避免读路径加锁。 */
    private final CopyOnWriteArrayList<CacheMetrics> sinks = new CopyOnWriteArrayList<>();

    /** @param sink 新安装的观测出口 */
    public void addSink(CacheMetrics sink) {
        if (sink != null) {
            sinks.add(sink);
        }
    }

    /** @return 当前出口快照 */
    public List<CacheMetrics> sinks() {
        return List.copyOf(sinks);
    }

    /** {@inheritDoc} */
    @Override public void failure(CacheGaugeSource source, String operation) {
        sinks.forEach(sink -> sink.failure(source, operation));
    }
    /** {@inheritDoc} */
    @Override public void hit(CacheGaugeSource source) { sinks.forEach(sink -> sink.hit(source)); }
    /** {@inheritDoc} */
    @Override public void miss(CacheGaugeSource source) { sinks.forEach(sink -> sink.miss(source)); }
    /** {@inheritDoc} */
    @Override public void load(CacheGaugeSource source, String result) {
        sinks.forEach(sink -> sink.load(source, result));
    }
    /** {@inheritDoc} */
    @Override public void coalescedWait(CacheGaugeSource source) {
        sinks.forEach(sink -> sink.coalescedWait(source));
    }
    /** {@inheritDoc} */
    @Override public void write(CacheGaugeSource source, String result) {
        sinks.forEach(sink -> sink.write(source, result));
    }
    /** {@inheritDoc} */
    @Override public void eviction(CacheGaugeSource source, String result) {
        sinks.forEach(sink -> sink.eviction(source, result));
    }
    /** {@inheritDoc} */
    @Override public void registerCache(CacheGaugeSource source) {
        sinks.forEach(sink -> sink.registerCache(source));
    }
}
