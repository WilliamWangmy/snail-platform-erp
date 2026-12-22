package com.snail.platform.framework.core.clock;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * 统一时间抽象。
 *
 * <p>业务与框架代码通过本接口获取当前时间，避免直接依赖系统时钟，便于测试固定时间与 UTC/时区换算。</p>
 */
public interface SnailClock {

    /**
     * 获取当前 UTC 时刻。
     *
     * @return 当前时刻
     */
    Instant now();

    /**
     * 获取默认时区。
     *
     * @return 时区
     */
    ZoneId zone();

    /**
     * 获取指定时区下的当前日期。
     *
     * @param targetZone 目标时区
     * @return 当前日期
     */
    LocalDate today(ZoneId targetZone);
}
