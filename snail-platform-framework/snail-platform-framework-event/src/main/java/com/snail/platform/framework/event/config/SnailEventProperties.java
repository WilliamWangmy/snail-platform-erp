package com.snail.platform.framework.event.config;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * framework-event 配置属性，绑定前缀 {@code snail.event}。
 */
@ConfigurationProperties(prefix = "snail.event")
public class SnailEventProperties implements InitializingBean {

    /** 单条事件序列化载荷上限的最大允许值（4 MiB）。 */
    private static final int MAX_PAYLOAD_LIMIT = 4 * 1024 * 1024;
    /** 任意时长属性的有限上界，避免永久等待或租约。 */
    private static final Duration DURATION_LIMIT = Duration.ofDays(3650);
    /** 轮询间隔上界。 */
    private static final Duration POLL_LIMIT = Duration.ofHours(1);

    /** 是否启用事件自动装配。 */
    private boolean enabled = true;
    /** 显式启用 Outbox 的生产者模块；声明了本地订阅的模块会自动加入。 */
    private List<String> modules = new ArrayList<>();
    /** 完整载荷序列化后的最大 UTF-8 字节数。 */
    private int maxPayloadBytes = 262144;
    /** 内置中继配置。 */
    private Relay relay = new Relay();
    /** 失败重试配置。 */
    private Retry retry = new Retry();
    /** 历史数据清理配置。 */
    private Cleanup cleanup = new Cleanup();

    @Override
    public void afterPropertiesSet() {
        validate();
    }

    /**
     * 校验配置的类型、范围与组合约束；失败时阻止应用启动。
     */
    public void validate() {
        validateModules();
        if (maxPayloadBytes < 1 || maxPayloadBytes > MAX_PAYLOAD_LIMIT) {
            throw invalid("snail.event.max-payload-bytes must be between 1 and " + MAX_PAYLOAD_LIMIT);
        }
        requireDuration(relay.pollInterval, "snail.event.relay.poll-interval", POLL_LIMIT);
        requireDuration(relay.leaseDuration, "snail.event.relay.lease-duration", DURATION_LIMIT);
        requireRange(relay.batchSize, 1, 500, "snail.event.relay.batch-size");
        requireRange(relay.workerCount, 1, 32, "snail.event.relay.worker-count");
        requireRange(retry.maxAttempts, 1, 100, "snail.event.retry.max-attempts");
        requireDuration(retry.initialBackoff, "snail.event.retry.initial-backoff", DURATION_LIMIT);
        requireDuration(retry.maxBackoff, "snail.event.retry.max-backoff", DURATION_LIMIT);
        if (retry.initialBackoff.compareTo(retry.maxBackoff) > 0) {
            throw invalid("snail.event.retry.initial-backoff must not exceed max-backoff");
        }
        if (!Double.isFinite(retry.multiplier) || retry.multiplier <= 1.0d) {
            throw invalid("snail.event.retry.multiplier must be a finite number greater than 1");
        }
        requireDuration(cleanup.terminalRetention, "snail.event.cleanup.terminal-retention", DURATION_LIMIT);
        requireDuration(cleanup.inboxRetention, "snail.event.cleanup.inbox-retention", DURATION_LIMIT);
        requireRange(cleanup.batchSize, 1, 10000, "snail.event.cleanup.batch-size");
        Duration retryWindow = retry.maxBackoff.multipliedBy(retry.maxAttempts - 1L);
        if (cleanup.inboxRetention.compareTo(cleanup.terminalRetention.plus(retryWindow)) < 0) {
            throw invalid("snail.event.cleanup.inbox-retention must cover terminal-retention plus the maximum retry window");
        }
    }

    private void validateModules() {
        if (modules == null) {
            throw invalid("snail.event.modules must not be null");
        }
        Set<String> names = new HashSet<>();
        for (String module : modules) {
            if (module == null || module.isBlank() || module.length() > 64) {
                throw invalid("snail.event.modules entries must be non-blank and at most 64 characters");
            }
            if (!names.add(module)) {
                throw invalid("snail.event.modules must not contain duplicate module: " + module);
            }
        }
    }

    private static void requireDuration(Duration value, String path, Duration limit) {
        if (value == null || value.isZero() || value.isNegative() || value.compareTo(limit) > 0) {
            throw invalid(path + " must be positive and no greater than " + limit);
        }
    }

    private static void requireRange(int value, int min, int max, String path) {
        if (value < min || value > max) {
            throw invalid(path + " must be between " + min + " and " + max);
        }
    }

    private static IllegalArgumentException invalid(String message) {
        return new IllegalArgumentException(message);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public List<String> getModules() {
        return modules;
    }

    public void setModules(List<String> modules) {
        this.modules = modules == null ? null : new ArrayList<>(modules);
    }

    public int getMaxPayloadBytes() {
        return maxPayloadBytes;
    }

    public void setMaxPayloadBytes(int maxPayloadBytes) {
        this.maxPayloadBytes = maxPayloadBytes;
    }

    public Relay getRelay() {
        return relay;
    }

    public void setRelay(Relay relay) {
        this.relay = relay;
    }

    public Retry getRetry() {
        return retry;
    }

    public void setRetry(Retry retry) {
        this.retry = retry;
    }

    public Cleanup getCleanup() {
        return cleanup;
    }

    public void setCleanup(Cleanup cleanup) {
        this.cleanup = cleanup;
    }

    /** 内置中继属性。 */
    public static class Relay {

        /** 是否启动内置中继。 */
        private boolean enabled = true;
        /** 无任务时的轮询间隔。 */
        private Duration pollInterval = Duration.ofSeconds(1);
        /** 单次领取任务数上限。 */
        private int batchSize = 50;
        /** 本实例并发分发线程数。 */
        private int workerCount = 4;
        /** PROCESSING 任务租约时长。 */
        private Duration leaseDuration = Duration.ofSeconds(30);

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public Duration getPollInterval() {
            return pollInterval;
        }

        public void setPollInterval(Duration pollInterval) {
            this.pollInterval = pollInterval;
        }

        public int getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(int batchSize) {
            this.batchSize = batchSize;
        }

        public int getWorkerCount() {
            return workerCount;
        }

        public void setWorkerCount(int workerCount) {
            this.workerCount = workerCount;
        }

        public Duration getLeaseDuration() {
            return leaseDuration;
        }

        public void setLeaseDuration(Duration leaseDuration) {
            this.leaseDuration = leaseDuration;
        }
    }

    /** 重试退避属性。 */
    public static class Retry {

        /** 单个投递任务的总尝试次数。 */
        private int maxAttempts = 8;
        /** 首次失败后的等待基数。 */
        private Duration initialBackoff = Duration.ofSeconds(1);
        /** 退避等待上限。 */
        private Duration maxBackoff = Duration.ofMinutes(5);
        /** 指数退避倍率。 */
        private double multiplier = 2.0d;

        public int getMaxAttempts() {
            return maxAttempts;
        }

        public void setMaxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
        }

        public Duration getInitialBackoff() {
            return initialBackoff;
        }

        public void setInitialBackoff(Duration initialBackoff) {
            this.initialBackoff = initialBackoff;
        }

        public Duration getMaxBackoff() {
            return maxBackoff;
        }

        public void setMaxBackoff(Duration maxBackoff) {
            this.maxBackoff = maxBackoff;
        }

        public double getMultiplier() {
            return multiplier;
        }

        public void setMultiplier(double multiplier) {
            this.multiplier = multiplier;
        }
    }

    /** 清理任务属性。 */
    public static class Cleanup {

        /** 是否启用历史清理。 */
        private boolean enabled = true;
        /** COMPLETED/SKIPPED 事件及投递的保留时长。 */
        private Duration terminalRetention = Duration.ofDays(7);
        /** 已完成消费幂等记录的保留时长。 */
        private Duration inboxRetention = Duration.ofDays(30);
        /** 单批清理行数上限。 */
        private int batchSize = 500;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public Duration getTerminalRetention() {
            return terminalRetention;
        }

        public void setTerminalRetention(Duration terminalRetention) {
            this.terminalRetention = terminalRetention;
        }

        public Duration getInboxRetention() {
            return inboxRetention;
        }

        public void setInboxRetention(Duration inboxRetention) {
            this.inboxRetention = inboxRetention;
        }

        public int getBatchSize() {
            return batchSize;
        }

        public void setBatchSize(int batchSize) {
            this.batchSize = batchSize;
        }
    }
}
