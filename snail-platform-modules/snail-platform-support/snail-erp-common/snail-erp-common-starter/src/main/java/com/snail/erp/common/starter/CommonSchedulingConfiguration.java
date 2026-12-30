package com.snail.erp.common.starter;

import com.snail.erp.common.config.CommonProperties;
import com.snail.erp.common.config.CommonSchedulingService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * common 本地调度自动装配：仅当 {@code snail.common.scheduling.enabled=true} 时创建调度线程与任务规划。
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "snail.common.scheduling", name = "enabled", havingValue = "true")
public class CommonSchedulingConfiguration {

    /**
     * 单线程调度器；任务内部按租户串行执行，避免同一 JVM 内重复并发扫描同一批数据。
     *
     * @return 调度线程池
     */
    @Bean(destroyMethod = "shutdown")
    public ThreadPoolTaskScheduler commonTaskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("snail-common-");
        scheduler.setWaitForTasksToCompleteOnShutdown(false);
        return scheduler;
    }

    /**
     * 注册通知、公告与文件清理的周期任务。
     *
     * @param taskScheduler 调度器
     * @param properties 模块配置
     * @param schedulingService 调度服务
     * @return 任务启动器
     */
    @Bean
    public CommonScheduledJobs commonScheduledJobs(@Qualifier("commonTaskScheduler") ThreadPoolTaskScheduler taskScheduler,
                                                   CommonProperties properties,
                                                   CommonSchedulingService schedulingService) {
        return new CommonScheduledJobs(taskScheduler, properties, schedulingService);
    }
}
