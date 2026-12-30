package com.snail.erp.common.starter;

import static org.assertj.core.api.Assertions.assertThat;

import com.snail.erp.common.application.file.FileCleanupService;
import com.snail.erp.common.application.notify.AnnouncementScheduler;
import com.snail.erp.common.application.notify.NotificationScheduler;
import com.snail.erp.common.config.CommonContext;
import com.snail.erp.common.config.CommonProperties;
import com.snail.erp.common.config.CommonSchedulingService;
import com.snail.platform.framework.core.clock.SnailClock;
import com.snail.platform.framework.data.tenant.TenantProvider;
import com.snail.platform.framework.security.config.SnailSecurityProperties;
import com.snail.platform.framework.security.context.DefaultSecurityContextFacade;
import com.snail.platform.framework.security.task.SystemIdentityManager;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ScheduledFuture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * 本地调度服务单测：验证系统身份作用域、租户隔离、失败隔离、SYSTEM 审计映射与任务注册。
 */
class CommonSchedulingServiceTest {

    /** 创建无租户提供者、无自定义时钟的测试上下文。 */
    private CommonContext newContext() {
        StaticListableBeanFactory factory = new StaticListableBeanFactory();
        ObjectProvider<TenantProvider> tenants = factory.getBeanProvider(TenantProvider.class);
        ObjectProvider<SnailClock> clocks = factory.getBeanProvider(SnailClock.class);
        return new CommonContext(tenants, new DefaultSecurityContextFacade(), clocks);
    }

    /** 创建配置了全局系统主体、可操作任意正租户的系统身份管理器。 */
    private SystemIdentityManager newIdentityManager() {
        SnailSecurityProperties properties = new SnailSecurityProperties();
        SnailSecurityProperties.SystemPrincipalProperties system =
                new SnailSecurityProperties.SystemPrincipalProperties();
        system.setOperatorId(999999L);
        system.setDisplayName("system");
        system.setAllTenants(true);
        properties.setSystemPrincipal(system);
        return new SystemIdentityManager(properties);
    }

    /** 构造可记录租户/审计身份并返回固定处理数的通知调度替身。 */
    private NotificationScheduler notifications(CommonContext context, List<Long> tenants, List<Long> actors,
                                                 List<String> names, int result) {
        return new NotificationScheduler(null, null, null, null, null, null) {
            @Override
            public int scanDueMessages() {
                tenants.add(context.requireTenantId());
                actors.add(context.actorId());
                names.add(context.actorName());
                return result;
            }
        };
    }

    /** 构造返回固定处理数的公告调度替身。 */
    private AnnouncementScheduler announcements(CommonContext context, List<Long> tenants, List<Long> actors,
                                                List<String> names, int publish, int expire) {
        return new AnnouncementScheduler(null) {
            @Override
            public int publishDue() {
                tenants.add(context.requireTenantId());
                actors.add(context.actorId());
                names.add(context.actorName());
                return publish;
            }

            @Override
            public int expireDue() {
                tenants.add(context.requireTenantId());
                actors.add(context.actorId());
                names.add(context.actorName());
                return expire;
            }
        };
    }

    /** 构造返回固定处理数的文件清理替身。 */
    private FileCleanupService files(CommonContext context, List<Long> tenants, List<Long> actors,
                                     List<String> names, int result) {
        return new FileCleanupService(null) {
            @Override
            public int cleanup() {
                tenants.add(context.requireTenantId());
                actors.add(context.actorId());
                names.add(context.actorName());
                return result;
            }
        };
    }

    @Test
    void bindsSystemIdentityPerTenantDeduplicatesTenantsAndMapsAuditActorToSystem() {
        CommonProperties properties = new CommonProperties();
        properties.getScheduling().setTenantIds(List.of(101L, 202L, 101L, 0L, -1L));
        CommonContext context = newContext();
        List<Long> tenants = new ArrayList<>();
        List<Long> actors = new ArrayList<>();
        List<String> names = new ArrayList<>();
        CommonSchedulingService service = new CommonSchedulingService(newIdentityManager(), properties,
                notifications(context, tenants, actors, names, 1),
                announcements(context, tenants, actors, names, 2, 3),
                files(context, tenants, actors, names, 4));

        assertThat(service.runOnce()).isEqualTo(20);
        assertThat(tenants).containsExactly(101L, 202L, 101L, 202L, 101L, 202L, 101L, 202L);
        assertThat(actors).containsOnly(0L);
        assertThat(names).containsOnly("SYSTEM");
    }

    @Test
    void continuesWithOtherTenantsWhenOneTenantTaskFails() {
        CommonProperties properties = new CommonProperties();
        properties.getScheduling().setTenantIds(List.of(101L, 202L));
        CommonContext context = newContext();
        List<Long> attempted = new ArrayList<>();
        NotificationScheduler notifications = new NotificationScheduler(null, null, null, null, null, null) {
            @Override
            public int scanDueMessages() {
                long tenantId = context.requireTenantId();
                attempted.add(tenantId);
                if (tenantId == 101L) {
                    throw new IllegalStateException("simulated task failure");
                }
                return 1;
            }
        };
        CommonSchedulingService service = new CommonSchedulingService(newIdentityManager(), properties,
                notifications, new AnnouncementScheduler(null), new FileCleanupService(null));

        assertThat(service.runNotifications()).isEqualTo(1);
        assertThat(attempted).containsExactly(101L, 202L);
        assertThat(context.currentPrincipal()).isEmpty();
    }

    @Test
    void scheduledJobsRegisterThreeFixedDelayTasks() {
        CommonProperties properties = new CommonProperties();
        properties.getScheduling().setTenantIds(List.of(1L));
        List<Duration> delays = new ArrayList<>();
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler() {
            @Override
            public ScheduledFuture<?> scheduleWithFixedDelay(Runnable task, Instant startTime, Duration delay) {
                delays.add(delay);
                return null;
            }
        };
        CommonScheduledJobs jobs = new CommonScheduledJobs(scheduler, properties,
                new CommonSchedulingService(newIdentityManager(), properties,
                        new NotificationScheduler(null, null, null, null, null, null) {
                            @Override
                            public int scanDueMessages() {
                                return 0;
                            }
                        }, new AnnouncementScheduler(null), new FileCleanupService(null)));

        jobs.run(null);

        assertThat(delays).containsExactly(Duration.ofSeconds(30), Duration.ofSeconds(60), Duration.ofHours(1));
    }
}
