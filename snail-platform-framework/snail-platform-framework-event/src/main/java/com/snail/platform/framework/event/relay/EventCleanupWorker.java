package com.snail.platform.framework.event.relay;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;

/**
 * 按固定周期触发一轮安全清理；单轮异常不终止后续调度，停机时等待正在执行的清理结束。
 */
public final class EventCleanupWorker implements SmartLifecycle {

    /** 清理安全日志，仅记录异常类别。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(EventCleanupWorker.class);
    /** 默认清理周期。 */
    private static final Duration DEFAULT_INTERVAL = Duration.ofHours(1);
    /** 默认首次清理前的等待时间，避开应用启动阶段。 */
    private static final Duration DEFAULT_INITIAL_DELAY = Duration.ofMinutes(1);

    /** 单轮清理动作。 */
    private final Runnable cleanupAction;
    /** 两次清理之间的固定延迟毫秒数。 */
    private final long intervalMillis;
    /** 首次清理延迟毫秒数。 */
    private final long initialDelayMillis;
    /** 单线程清理调度器。 */
    private ScheduledExecutorService scheduler;
    /** 是否处于运行状态。 */
    private volatile boolean running;

    /**
     * 使用默认周期创建后台清理工作器。
     *
     * @param cleanup 单轮清理组件
     */
    public EventCleanupWorker(EventCleanup cleanup) {
        this(Objects.requireNonNull(cleanup, "cleanup")::cleanupOnce,
                DEFAULT_INTERVAL.toMillis(), DEFAULT_INITIAL_DELAY.toMillis());
    }

    /**
     * 使用指定动作与周期创建后台清理工作器，供受控测试使用。
     *
     * @param cleanupAction 单轮清理动作
     * @param intervalMillis 清理周期毫秒数
     * @param initialDelayMillis 首次清理延迟毫秒数
     */
    EventCleanupWorker(Runnable cleanupAction, long intervalMillis, long initialDelayMillis) {
        this.cleanupAction = Objects.requireNonNull(cleanupAction, "cleanupAction");
        if (intervalMillis < 1 || initialDelayMillis < 0) {
            throw new IllegalArgumentException("cleanup schedule intervals are invalid");
        }
        this.intervalMillis = intervalMillis;
        this.initialDelayMillis = initialDelayMillis;
    }

    @Override
    public void start() {
        if (running) {
            return;
        }
        running = true;
        scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "snail-event-cleanup-scheduler");
            thread.setDaemon(true);
            return thread;
        });
        scheduler.scheduleWithFixedDelay(
                this::safeCleanup, initialDelayMillis, intervalMillis, TimeUnit.MILLISECONDS);
    }

    private void safeCleanup() {
        if (!running) {
            return;
        }
        try {
            cleanupAction.run();
        } catch (Throwable failure) {
            if (failure instanceof Error fatal) {
                running = false;
                ScheduledExecutorService current = scheduler;
                if (current != null) {
                    current.shutdownNow();
                }
                LOGGER.error("event cleanup round failed, type={}", failure.getClass().getSimpleName());
                throw fatal;
            }
            LOGGER.error("event cleanup round failed, type={}", failure.getClass().getSimpleName());
        }
    }

    @Override
    public void stop() {
        running = false;
        ScheduledExecutorService current = scheduler;
        if (current == null) {
            return;
        }
        current.shutdown();
        try {
            if (!current.awaitTermination(10, TimeUnit.SECONDS)) {
                current.shutdownNow();
                if (!current.awaitTermination(5, TimeUnit.SECONDS)) {
                    LOGGER.error("event cleanup scheduler did not terminate after shutdown");
                }
            }
        } catch (InterruptedException failure) {
            current.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }
}
