package com.snail.platform.framework.event.retry;

import com.snail.platform.framework.event.config.SnailEventProperties;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.random.RandomGenerator;

/**
 * 指数退避与有界随机抖动计算器。
 */
public final class RetryPolicy {

    /** 事件重试配置。 */
    private final SnailEventProperties.Retry retry;

    /**
     * 创建重试策略。
     *
     * @param retry 重试配置
     */
    public RetryPolicy(SnailEventProperties.Retry retry) {
        this.retry = Objects.requireNonNull(retry, "retry");
    }

    /**
     * 计算第 N 次失败后的持久化等待时长。
     *
     * @param failedAttempts 已失败的尝试次数，从 1 开始
     * @param random 抖动源
     * @return 介于基础退避一半与完整退避之间、且不超过 max-backoff 的时长
     */
    public Duration delayAfter(int failedAttempts, RandomGenerator random) {
        Objects.requireNonNull(random, "random");
        if (failedAttempts < 1) {
            throw new IllegalArgumentException("failedAttempts must be positive");
        }
        double exponent = Math.min(failedAttempts - 1, 62);
        double raw = retry.getInitialBackoff().toNanos() * Math.pow(retry.getMultiplier(), exponent);
        long capped = (long) Math.min(raw, retry.getMaxBackoff().toNanos());
        // 仅在有界范围内加入随机抖动，避免多实例同时重试和无限放大等待。
        long jittered = (long) (capped * (0.5d + random.nextDouble() * 0.5d));
        return Duration.ofNanos(Math.max(1L, jittered));
    }

    /**
     * 计算下一次可领取时刻。
     *
     * @param now 当前时刻
     * @param failedAttempts 已失败次数
     * @param random 抖动源
     * @return 下次尝试时间
     */
    public Instant nextAttempt(Instant now, int failedAttempts, RandomGenerator random) {
        return now.plus(delayAfter(failedAttempts, random));
    }
}
