package com.snail.erp.common.application.notify;

import org.springframework.stereotype.Component;

/**
 * 公告调度器：推进到点的定时发布与已过期的已发布公告。
 *
 * <p>不自行启动定时线程，由外部调度或运维任务调用 {@link #publishDue()}、{@link #expireDue()}。</p>
 */
@Component
public class AnnouncementScheduler {

    /** 公告应用服务。 */
    private final AnnouncementApplicationService announcementService;

    /**
     * 创建公告调度器。
     *
     * @param announcementService 公告应用服务
     */
    public AnnouncementScheduler(AnnouncementApplicationService announcementService) {
        this.announcementService = announcementService;
    }

    /**
     * 将当前租户到点的 SCHEDULED 公告置为 PUBLISHED。
     *
     * @return 本次发布数量
     */
    public int publishDue() {
        return announcementService.publishDueAnnouncements();
    }

    /**
     * 将当前租户已过期的 PUBLISHED 公告置为 EXPIRED。
     *
     * @return 本次过期数量
     */
    public int expireDue() {
        return announcementService.expireDueAnnouncements();
    }
}
