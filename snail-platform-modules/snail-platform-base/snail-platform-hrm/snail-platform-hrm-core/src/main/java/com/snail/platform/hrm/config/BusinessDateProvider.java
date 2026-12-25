package com.snail.platform.hrm.config;

import com.snail.platform.framework.core.clock.SnailClock;
import com.snail.platform.framework.core.clock.SystemSnailClock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * 业务日期提供者：所有“今天”只由 SnailClock 的 UTC 瞬时按 snail.hrm.business-zone 换算。
 */
@Component
public class BusinessDateProvider {

    /** 统一可替换时钟。 */
    private final SnailClock clock;
    /** 业务日期换算时区。 */
    private final ZoneId businessZone;

    /**
     * 优先使用容器提供的可替换时钟，缺失时退回系统 UTC 时钟。
     *
     * @param clockProvider 统一时钟提供者
     * @param properties HRM 配置
     */
    public BusinessDateProvider(ObjectProvider<SnailClock> clockProvider, HrmProperties properties) {
        SnailClock available = clockProvider.getIfAvailable();
        this.clock = available == null ? SystemSnailClock.INSTANCE : available;
        this.businessZone = properties.resolvedBusinessZone();
    }

    /**
     * 返回当前业务日。
     *
     * @return 业务时区下的今天
     */
    public LocalDate today() {
        return LocalDate.ofInstant(clock.now(), businessZone);
    }

    /**
     * 返回当前 UTC 瞬时，供审计日志与事件发生时刻使用。
     *
     * @return 当前瞬时
     */
    public Instant now() {
        return clock.now();
    }

    /**
     * 返回业务时区。
     *
     * @return 业务时区
     */
    public ZoneId zone() {
        return businessZone;
    }
}
