package com.snail.platform.framework.core.clock;

import com.snail.platform.framework.core.constant.SnailConstants;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;

/**
 * 基于系统时钟的 {@link SnailClock} 默认实现。
 */
public final class SystemSnailClock implements SnailClock {

    /** 默认 UTC 时区的共享实例。 */
    public static final SystemSnailClock INSTANCE = new SystemSnailClock();

    /** 默认时区。 */
    private final ZoneId defaultZone;

    /**
     * 使用默认 UTC 时区构造时钟。
     */
    public SystemSnailClock() {
        this(SnailConstants.UTC);
    }

    /**
     * 使用指定默认时区构造时钟。
     *
     * @param defaultZone 默认时区，不得为空
     */
    public SystemSnailClock(ZoneId defaultZone) {
        this.defaultZone = Objects.requireNonNull(defaultZone, "defaultZone must not be null");
    }

    /**
     * 获取系统当前 UTC 时刻。
     *
     * @return 当前时刻
     */
    @Override
    public Instant now() {
        // 返回系统当前 UTC 时刻
        return Instant.now();
    }

    /**
     * 获取默认时区。
     *
     * @return 默认时区
     */
    @Override
    public ZoneId zone() {
        return defaultZone;
    }

    /**
     * 获取指定时区下的当前日期。
     *
     * @param targetZone 目标时区，为空时使用默认时区
     * @return 当前日期
     */
    @Override
    public LocalDate today(ZoneId targetZone) {
        // 未指定目标时区时使用默认时区
        ZoneId zone = targetZone == null ? defaultZone : targetZone;
        return LocalDate.ofInstant(now(), zone);
    }
}
