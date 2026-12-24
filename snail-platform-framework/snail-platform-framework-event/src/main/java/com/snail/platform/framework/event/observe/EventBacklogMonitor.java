package com.snail.platform.framework.event.observe;

import com.snail.platform.framework.event.config.EventModuleResources;
import com.snail.platform.framework.event.config.EventModuleResourcesProvider;
import com.snail.platform.framework.event.store.OutboxRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 按模块读取 Outbox 投递积压，并用短期缓存限制指标采集和健康请求触发数据库查询的频率。
 */
public final class EventBacklogMonitor {

    /** 同一快照允许复用的最长时间，避免每次 gauge 回调都扫描聚合查询。 */
    private static final long CACHE_TTL_NANOS = Duration.ofSeconds(1).toNanos();
    /** 启用的模块资源。 */
    private final List<EventModuleResources> resources;
    /** 用于计算最老任务年龄的时钟。 */
    private final Clock clock;
    /** 最近一次成功加载的全部模块快照。 */
    private volatile Cache cache;

    /**
     * 创建投递积压监视器。
     *
     * @param provider 模块资源
     * @param clock 时钟
     */
    public EventBacklogMonitor(EventModuleResourcesProvider provider, Clock clock) {
        this.resources = Objects.requireNonNull(provider, "provider").all();
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * 获取全部模块的积压快照；一秒内重复调用复用同一成功结果，查询异常不写入缓存。
     *
     * @return 按模块 id 索引的不可变快照
     */
    public Map<String, EventBacklog> snapshot() {
        long now = System.nanoTime();
        Cache current = cache;
        if (current != null && now - current.loadedAtNanos() < CACHE_TTL_NANOS) {
            return current.values();
        }
        synchronized (this) {
            current = cache;
            now = System.nanoTime();
            if (current != null && now - current.loadedAtNanos() < CACHE_TTL_NANOS) {
                return current.values();
            }
            Map<String, EventBacklog> loaded = new LinkedHashMap<>();
            for (EventModuleResources resource : resources) {
                loaded.put(resource.moduleId(),
                        new OutboxRepository(resource.jdbcTemplate()).backlog(resource.moduleId()));
            }
            Map<String, EventBacklog> frozen = Map.copyOf(loaded);
            cache = new Cache(now, frozen);
            return frozen;
        }
    }

    /**
     * 获取模块 id 列表，用于在指标注册时生成有限的 module 标签集合。
     *
     * @return 启用模块 id
     */
    public Set<String> moduleIds() {
        Set<String> ids = new java.util.LinkedHashSet<>();
        resources.forEach(resource -> ids.add(resource.moduleId()));
        return Set.copyOf(ids);
    }

    /**
     * 读取单个模块的积压；采集失败时返回不可用标记，指标输出 NaN 而不是把故障伪装成零积压。
     *
     * @param moduleId 模块 id
     * @return 当前快照或不可用快照
     */
    public EventBacklog backlog(String moduleId) {
        try {
            return snapshot().getOrDefault(moduleId, EventBacklog.empty(moduleId));
        } catch (RuntimeException unavailable) {
            return EventBacklog.unavailable(moduleId);
        }
    }

    /**
     * 读取当前模块计数。
     *
     * @param moduleId 模块 id
     * @param state PENDING、RETRY_WAIT、PROCESSING、DEAD 或 SKIPPED
     * @return 对应状态数量
     */
    public double count(String moduleId, String state) {
        EventBacklog value = backlog(moduleId);
        if (!value.isAvailable()) {
            return Double.NaN;
        }
        return switch (state) {
            case "PENDING" -> value.pending();
            case "RETRY_WAIT" -> value.retryWait();
            case "PROCESSING" -> value.processing();
            case "DEAD" -> value.dead();
            case "SKIPPED" -> value.skipped();
            default -> throw new IllegalArgumentException("unknown event delivery state: " + state);
        };
    }

    /**
     * 读取最老 PENDING/RETRY_WAIT 或 PROCESSING 任务的年龄秒数。
     *
     * @param moduleId 模块 id
     * @param processing 是否读取 PROCESSING；否则读取待处理任务
     * @return 非负年龄秒数，无任务时为零
     */
    public double ageSeconds(String moduleId, boolean processing) {
        EventBacklog value = backlog(moduleId);
        if (!value.isAvailable()) {
            return Double.NaN;
        }
        return ageSeconds(processing ? value.oldestProcessingAt() : value.oldestPendingAt());
    }

    /**
     * 计算指定起始时刻到当前时钟的秒数。
     *
     * @param since 起始时刻，可为空
     * @return 非负秒数
     */
    public double ageSeconds(Instant since) {
        if (since == null) {
            return 0d;
        }
        return Math.max(0d, Duration.between(since, Instant.now(clock)).toMillis() / 1000d);
    }

    /** 一次成功加载的不可变快照及其加载时刻。 */
    private record Cache(long loadedAtNanos, Map<String, EventBacklog> values) { }
}
