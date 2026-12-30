package com.snail.erp.common.config;

import com.snail.erp.common.application.file.FileCleanupService;
import com.snail.erp.common.application.notify.AnnouncementScheduler;
import com.snail.erp.common.application.notify.NotificationScheduler;
import com.snail.platform.framework.security.task.IdentityScope;
import com.snail.platform.framework.security.task.SystemIdentityManager;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.ToIntFunction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * common 本地调度入口：逐租户绑定受信任系统身份后执行通知、公告与文件清理任务。
 *
 * <p>系统主体只提供合法审计身份与租户作用域，真正执行时仍由数据层租户拦截器约束在目标租户内；
 * 多实例并发由各任务自身的 CAS/条件更新保证正确性。单个租户或单个任务失败只记录日志并等待下一轮，
 * 不阻断其他租户或任务。</p>
 */
@Service
public class CommonSchedulingService {

    /** 日志仅记录任务名、租户 ID 与异常类型，不输出消息正文、对象 Key 或用户数据。 */
    private static final Logger log = LoggerFactory.getLogger(CommonSchedulingService.class);

    /** 系统主体管理器。 */
    private final SystemIdentityManager identityManager;
    /** 调度配置。 */
    private final CommonProperties properties;
    /** 通知调度器。 */
    private final NotificationScheduler notificationScheduler;
    /** 公告调度器。 */
    private final AnnouncementScheduler announcementScheduler;
    /** 文件清理服务。 */
    private final FileCleanupService fileCleanupService;

    /**
     * 创建本地调度服务。
     *
     * @param identityManager 系统主体管理器
     * @param properties 模块配置
     * @param notificationScheduler 通知调度器
     * @param announcementScheduler 公告调度器
     * @param fileCleanupService 文件清理服务
     */
    public CommonSchedulingService(SystemIdentityManager identityManager, CommonProperties properties,
                                   NotificationScheduler notificationScheduler,
                                   AnnouncementScheduler announcementScheduler,
                                   FileCleanupService fileCleanupService) {
        this.identityManager = identityManager;
        this.properties = properties;
        this.notificationScheduler = notificationScheduler;
        this.announcementScheduler = announcementScheduler;
        this.fileCleanupService = fileCleanupService;
    }

    /**
     * 扫描所有已配置租户的通知定时消息、过期取消、投递重试与失联回收。
     *
     * @return 本轮处理数量
     */
    public int runNotifications() {
        return runPerTenant("notify-message", tenantId -> notificationScheduler.scanDueMessages());
    }

    /**
     * 扫描所有已配置租户的公告定时发布与到期过期。
     *
     * @return 本轮处理数量
     */
    public int runAnnouncements() {
        return runPerTenant("announcement-publish", tenantId -> announcementScheduler.publishDue())
                + runPerTenant("announcement-expire", tenantId -> announcementScheduler.expireDue());
    }

    /**
     * 清理所有已配置租户的过期上传会话、未绑定文件与已删除对象。
     *
     * @return 本轮处理数量
     */
    public int runFileCleanup() {
        return runPerTenant("file-cleanup", tenantId -> fileCleanupService.cleanup());
    }

    /**
     * 依次执行一轮全部本地任务，供 XXL-Job Handler 或运维入口复用。
     *
     * @return 本轮处理数量
     */
    public int runOnce() {
        return runNotifications() + runAnnouncements() + runFileCleanup();
    }

    /**
     * 在受信任系统身份与目标租户作用域内执行单个任务。
     *
     * @param jobName 任务名
     * @param action 接受租户 ID 的任务
     * @return 本轮处理数量
     */
    private int runPerTenant(String jobName, ToIntFunction<Long> action) {
        Set<Long> tenantIds = configuredTenantIds();
        if (tenantIds.isEmpty()) {
            log.debug("common schedule job={} skipped because no tenantIds configured", jobName);
            return 0;
        }
        int total = 0;
        for (Long tenantId : tenantIds) {
            try (IdentityScope ignored = identityManager.openForTenant(tenantId)) {
                total += action.applyAsInt(tenantId);
            } catch (RuntimeException ex) {
                log.warn("common schedule job={} tenantId={} failed with {}",
                        jobName, tenantId, ex.getClass().getSimpleName());
            }
        }
        return total;
    }

    /**
     * 读取并清洗配置的租户 ID；重复值去重，非正数跳过。
     *
     * @return 可执行租户列表
     */
    private Set<Long> configuredTenantIds() {
        Set<Long> result = new LinkedHashSet<>();
        if (properties.getScheduling() == null || properties.getScheduling().getTenantIds() == null) {
            return result;
        }
        for (Long tenantId : properties.getScheduling().getTenantIds()) {
            if (tenantId != null && tenantId > 0) {
                result.add(tenantId);
            }
        }
        return result;
    }

}
