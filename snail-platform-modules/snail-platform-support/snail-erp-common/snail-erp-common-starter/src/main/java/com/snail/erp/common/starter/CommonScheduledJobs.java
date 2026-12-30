package com.snail.erp.common.starter;

import com.snail.erp.common.config.CommonProperties;
import com.snail.erp.common.config.CommonSchedulingService;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * 应用启动后注册 common 周期任务；首次执行延迟默认 30 秒，之后按各配置间隔固定延迟执行。
 */
public final class CommonScheduledJobs implements ApplicationRunner {

    /** 启动约束日志。 */
    private static final Logger log = LoggerFactory.getLogger(CommonScheduledJobs.class);

    /** 调度器。 */
    private final ThreadPoolTaskScheduler taskScheduler;
    /** 模块配置。 */
    private final CommonProperties properties;
    /** 调度服务。 */
    private final CommonSchedulingService schedulingService;

    /**
     * 创建任务启动器。
     *
     * @param taskScheduler 调度器
     * @param properties 模块配置
     * @param schedulingService 调度服务
     */
    public CommonScheduledJobs(ThreadPoolTaskScheduler taskScheduler, CommonProperties properties,
                               CommonSchedulingService schedulingService) {
        this.taskScheduler = taskScheduler;
        this.properties = properties;
        this.schedulingService = schedulingService;
    }

    /**
     * 注册通知、公告与文件清理任务；未配置租户列表时只提示，不阻断应用启动。
     *
     * @param args 启动参数
     */
    @Override
    public void run(ApplicationArguments args) {
        CommonProperties.Scheduling scheduling = properties.getScheduling();
        if (scheduling.getTenantIds() == null || scheduling.getTenantIds().stream()
                .noneMatch(tenantId -> tenantId != null && tenantId > 0)) {
            log.warn("common scheduling is enabled but snail.common.scheduling.tenant-ids has no positive tenant id");
        }
        Duration initialDelay = nonNegative(scheduling.getInitialDelay(), Duration.ofSeconds(30));
        Instant firstRun = Instant.now().plus(initialDelay);
        taskScheduler.scheduleWithFixedDelay(schedulingService::runNotifications, firstRun,
                positive(properties.getNotify().getDispatchScanInterval(), Duration.ofSeconds(30)));
        taskScheduler.scheduleWithFixedDelay(schedulingService::runAnnouncements, firstRun,
                positive(properties.getNotify().getAnnouncementScanInterval(), Duration.ofSeconds(60)));
        taskScheduler.scheduleWithFixedDelay(schedulingService::runFileCleanup, firstRun,
                positive(scheduling.getFileCleanupInterval(), Duration.ofHours(1)));
    }

    /**
     * 返回正间隔，缺失或非正时使用兜底值，避免 TaskScheduler 拒绝注册。
     *
     * @param value 配置值
     * @param fallback 兜底值
     * @return 可注册间隔
     */
    private static Duration positive(Duration value, Duration fallback) {
        return value == null || value.isZero() || value.isNegative() ? fallback : value;
    }

    /**
     * 返回非负延迟，缺失或为负时使用兜底值。
     *
     * @param value 配置值
     * @param fallback 兜底值
     * @return 可注册延迟
     */
    private static Duration nonNegative(Duration value, Duration fallback) {
        return value == null || value.isNegative() ? fallback : value;
    }
}
