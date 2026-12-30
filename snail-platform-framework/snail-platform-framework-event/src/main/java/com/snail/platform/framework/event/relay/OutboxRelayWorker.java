package com.snail.platform.framework.event.relay;

import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;

/**
 * 事件中继的受控后台轮询生命周期。
 */
public final class OutboxRelayWorker implements SmartLifecycle {

    /** 轮询安全日志，仅记录异常类别。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(OutboxRelayWorker.class);

    /** 单轮中继。 */
    private final OutboxRelay relay;
    /** 轮询间隔毫秒。 */
    private final long pollIntervalMs;
    /** 轮询线程；只负责触发中继，不承载业务处理器。 */
    private ScheduledExecutorService scheduler;
    /** 是否正在运行。 */
    private volatile boolean running;

    /**
     * 创建中继后台工作器。
     *
     * @param relay 中继
     * @param pollIntervalMs 轮询间隔
     */
    public OutboxRelayWorker(OutboxRelay relay, long pollIntervalMs) {
        this.relay = Objects.requireNonNull(relay, "relay");
        if (pollIntervalMs < 1) {
            throw new IllegalArgumentException("pollIntervalMs must be positive");
        }
        this.pollIntervalMs = pollIntervalMs;
    }

    @Override
    public void start() {
        if (running) {
            return;
        }
        running = true;
        scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "snail-event-relay-scheduler");
            thread.setDaemon(true);
            return thread;
        });
        scheduler.scheduleWithFixedDelay(this::safeRound, 0L, pollIntervalMs, TimeUnit.MILLISECONDS);
    }

    private void safeRound() {
        if (!running) {
            return;
        }
        try {
            relay.relayOnce();
        } catch (Throwable failure) {
            // 单轮数据库暂不可用时等待下一次轮询；任务状态保留在数据库，由租约恢复。
            if (failure instanceof Error fatal) {
                running = false;
                stopPollingNow();
                LOGGER.error("event relay round failed, type={}, message={}",
                    failure.getClass().getSimpleName(), failure.getMessage());
                throw fatal;
            }
            LOGGER.error("event relay round failed, type={}, message={}",
                    failure.getClass().getSimpleName(), failure.getMessage());
            if (relay.isPoisoned()) {
                running = false;
                ScheduledExecutorService current = scheduler;
                if (current != null) {
                    current.shutdown();
                }
            }
        }
    }

    /** 遇到不可恢复错误时停止调度线程，并把运行状态留给健康检查观测。 */
    private void stopPollingNow() {
        ScheduledExecutorService current = scheduler;
        if (current != null) {
            current.shutdownNow();
        }
    }

    @Override
    public void stop() {
        running = false;
        if (scheduler != null) {
            scheduler.shutdown();
            try {
                if (!scheduler.awaitTermination(10, TimeUnit.SECONDS)) {
                    scheduler.shutdownNow();
                    if (!scheduler.awaitTermination(5, TimeUnit.SECONDS)) {
                        LOGGER.error("event relay scheduler did not terminate after shutdown");
                    }
                }
            } catch (InterruptedException failure) {
                scheduler.shutdownNow();
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}
