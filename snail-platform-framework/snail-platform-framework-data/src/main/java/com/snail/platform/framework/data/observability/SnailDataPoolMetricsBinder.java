package com.snail.platform.framework.data.observability;

import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry;
import com.snail.platform.framework.data.datasource.ModuleDataSourceRegistry.PoolMetrics;
import io.micrometer.core.instrument.FunctionCounter;
import io.micrometer.core.instrument.FunctionTimer;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import java.util.concurrent.TimeUnit;
import java.util.function.ToIntFunction;

/**
 * 将各模块连接池状态和连接借出耗时绑定到 Micrometer，不使用无法区分模块的全局池名。
 * 所有指标统一携带 module、pool、mode 标签，并在采集时读取注册表的实时快照。
 */
public final class SnailDataPoolMetricsBinder implements MeterBinder {

    /** 提供连接池快照，供注册后的指标回调按模块读取实时值。 */
    private final ModuleDataSourceRegistry dataSources;

    /**
     * 创建连接池指标绑定器。
     *
     * @param dataSources 模块数据源注册表
     */
    public SnailDataPoolMetricsBinder(ModuleDataSourceRegistry dataSources) {
        this.dataSources = dataSources;
    }

    /**
     * 为当前每个模块的连接池注册活跃、空闲、等待、总数、上限五个 gauge，
     * 以及成功借出次数的 FunctionTimer 和等待超时次数的 FunctionCounter。
     */
    @Override
    public void bindTo(MeterRegistry registry) {
        for (PoolMetrics metrics : dataSources.poolMetrics()) {
            String moduleId = metrics.moduleId();
            // 用模块、池名与部署模式区分同名或共享连接池。
            String[] tags = {
                "module", moduleId,
                "pool", metrics.poolName(),
                "mode", metrics.mode()
            };
            // 五个 gauge 延迟读取快照，Hikari 指标不可用或快照缺失时统一回落为 0。
            gauge(registry, "snail.data.pool.connections.active", tags, moduleId,
                    PoolMetrics::activeConnections, "Active connections in the module pool");
            gauge(registry, "snail.data.pool.connections.idle", tags, moduleId,
                    PoolMetrics::idleConnections, "Idle connections in the module pool");
            gauge(registry, "snail.data.pool.connections.waiting", tags, moduleId,
                    PoolMetrics::threadsAwaitingConnection, "Threads waiting for a connection from the module pool");
            gauge(registry, "snail.data.pool.connections.total", tags, moduleId,
                    PoolMetrics::totalConnections, "Total connections in the module pool");
            gauge(registry, "snail.data.pool.connections.max", tags, moduleId,
                    PoolMetrics::maximumPoolSize, "Configured maximum connections for the module pool");
            // 累积成功借出次数和纳秒耗时由 Micrometer 计算借出速率与平均耗时。
            FunctionTimer.builder(
                            "snail.data.pool.connections.acquire",
                            dataSources,
                            source -> completedAcquisitions(source, moduleId),
                            source -> acquisitionNanos(source, moduleId),
                            TimeUnit.NANOSECONDS)
                    .tags(tags)
                    .description("Completed connection acquisitions and time spent acquiring connections")
                    .register(registry);
            // 超时计数同样按实时快照读取，只在连接池等待超时后递增。
            FunctionCounter.builder(
                            "snail.data.pool.connections.timeout",
                            dataSources,
                            source -> timeoutFailures(source, moduleId))
                    .tags(tags)
                    .description("Connection acquisition attempts that failed because the pool timed out")
                    .register(registry);
        }
    }

    /**
     * 注册读取连接池快照的动态 gauge；Hikari 指标不可用或快照缺失时返回 0。
     *
     * @param registry 指标注册表
     * @param name 指标名称
     * @param tags 指标标签
     * @param moduleId 模块标识
     * @param value 从快照提取数值的函数
     * @param description 指标说明
     */
    private void gauge(
            MeterRegistry registry,
            String name,
            String[] tags,
            String moduleId,
            ToIntFunction<PoolMetrics> value,
            String description) {
        // 回调按模块 id 读取最新快照，避免在注册时固化连接数；不可读值保留为 NaN，不能误报为 0。
        Gauge.builder(name, dataSources, source -> {
                    PoolMetrics snapshot = source.poolMetricsFor(moduleId).orElse(null);
                    if (snapshot == null) {
                        return Double.NaN;
                    }
                    int current = value.applyAsInt(snapshot);
                    return current < 0 ? Double.NaN : (double) current;
                })
                .tags(tags)
                .description(description)
                .register(registry);
    }

    /**
     * 读取指定模块累计的成功借出次数，模块或快照不存在时返回 0。
     *
     * @param source 模块数据源注册表
     * @param moduleId 模块标识
     * @return 累计成功借出次数
     */
    private static long completedAcquisitions(ModuleDataSourceRegistry source, String moduleId) {
        return source.poolMetricsFor(moduleId).map(PoolMetrics::completedAcquisitions).orElse(0L);
    }

    /**
     * 读取指定模块累计的连接借出耗时，模块或快照不存在时返回 0。
     *
     * @param source 模块数据源注册表
     * @param moduleId 模块标识
     * @return 累计借出耗时，单位为纳秒
     */
    private static double acquisitionNanos(ModuleDataSourceRegistry source, String moduleId) {
        return source.poolMetricsFor(moduleId)
                .map(snapshot -> (double) snapshot.totalAcquisitionNanos())
                .orElse(0d);
    }

    /**
     * 读取指定模块累计的连接池等待超时次数，模块或快照不存在时返回 0。
     *
     * @param source 模块数据源注册表
     * @param moduleId 模块标识
     * @return 累计等待超时次数
     */
    private static double timeoutFailures(ModuleDataSourceRegistry source, String moduleId) {
        return source.poolMetricsFor(moduleId)
                .map(snapshot -> (double) snapshot.timeoutFailures())
                .orElse(0d);
    }
}
