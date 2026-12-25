package com.snail.platform.framework.event.observe;

import com.snail.platform.framework.event.relay.OutboxRelay;
import com.snail.platform.framework.event.relay.OutboxRelayWorker;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

/**
 * 事件模块健康检查：报告各生产者模块的持久化积压、最老任务年龄及中继运行/失败关闭状态。
 * 快照读取失败时返回 DOWN，仅输出异常简单类名，不泄露连接信息、SQL、事件载荷或身份数据。
 */
public final class SnailEventHealthIndicator implements HealthIndicator {

    /** 提供按模块缓存的 Outbox 积压。 */
    private final EventBacklogMonitor monitor;
    /** 可选的中继实例。 */
    private final ObjectProvider<OutboxRelay> relay;
    /** 可选的中继后台工作器。 */
    private final ObjectProvider<OutboxRelayWorker> worker;

    /**
     * 创建事件健康检查器。
     *
     * @param monitor 投递积压监视器
     * @param relay 可选中继
     * @param worker 可选轮询工作器
     */
    public SnailEventHealthIndicator(
            EventBacklogMonitor monitor,
            ObjectProvider<OutboxRelay> relay,
            ObjectProvider<OutboxRelayWorker> worker) {
        this.monitor = monitor;
        this.relay = relay;
        this.worker = worker;
    }

    /**
     * 汇总投递积压与中继状态；存储不可读、中继毒化或已启用工作器停止时返回 DOWN。
     *
     * @return 健康状态
     */
    @Override
    public Health health() {
        Map<String, Object> details = new LinkedHashMap<>();
        try {
            Map<String, Object> modules = new LinkedHashMap<>();
            for (Map.Entry<String, EventBacklog> entry : monitor.snapshot().entrySet()) {
                EventBacklog value = entry.getValue();
                Map<String, Object> counts = new LinkedHashMap<>();
                counts.put("pending", value.pending());
                counts.put("retryWait", value.retryWait());
                counts.put("processing", value.processing());
                counts.put("dead", value.dead());
                counts.put("skipped", value.skipped());
                counts.put("oldestPendingAgeSeconds", monitor.ageSeconds(value.oldestPendingAt()));
                counts.put("oldestProcessingAgeSeconds", monitor.ageSeconds(value.oldestProcessingAt()));
                modules.put(entry.getKey(), counts);
            }
            details.put("modules", modules);
        } catch (RuntimeException unavailable) {
            return Health.down()
                    .withDetail("error", unavailable.getClass().getSimpleName())
                    .build();
        }
        OutboxRelay relayInstance = relay.getIfAvailable();
        OutboxRelayWorker workerInstance = worker.getIfAvailable();
        boolean poisoned = relayInstance != null && relayInstance.isPoisoned();
        boolean claimFailed = relayInstance != null && relayInstance.lastClaimError() != null;
        boolean running = workerInstance != null && workerInstance.isRunning();
        Map<String, Object> relayDetails = new LinkedHashMap<>();
        relayDetails.put("schedulerRegistered", workerInstance != null);
        relayDetails.put("running", running);
        relayDetails.put("poisoned", poisoned);
        relayDetails.put("lastSuccessAt",
                relayInstance == null || relayInstance.lastSuccessAt() == null
                        ? "never" : relayInstance.lastSuccessAt().toString());
        relayDetails.put("lastClaimError",
                relayInstance == null || relayInstance.lastClaimError() == null
                        ? "none" : relayInstance.lastClaimError());
        details.put("relay", relayDetails);
        if (poisoned || claimFailed || workerInstance != null && !running) {
            return Health.down().withDetails(details).build();
        }
        return Health.up().withDetails(details).build();
    }
}
