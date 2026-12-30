package com.snail.erp.approval.application;

import com.snail.erp.approval.infrastructure.persistence.repository.ApprovalMessageRepository;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.core.error.BizException;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 抄送与站内消息服务。
 *
 * <p>所有查询都以当前安全上下文中的租户与用户为边界，用户只能看到自己的抄送和消息。</p>
 */
@Service
public class ApprovalMessageService {

    private final ApprovalJdbc db;
    private final ApprovalMessageRepository repository;

    public ApprovalMessageService(ApprovalJdbc db, ApprovalMessageRepository repository) {
        this.db = db;
        this.repository = repository;
    }

    /** 分页查询当前用户的抄送列表。 */
    public PageResult<Map<String, Object>> cc(int page, int size, boolean unreadOnly) {
        db.requirePermission("erp:approval:task:read");
        int p = Math.max(page, 1);
        int s = Math.min(Math.max(size, 1), 100);
        long tenantId = db.tenantId();
        String userId = db.userId();
        long total = repository.countCc(tenantId, userId, unreadOnly);
        List<Map<String, Object>> items = repository.ccItems(tenantId, userId, unreadOnly, s, (long) (p - 1) * s);
        return PageResult.of(items, total, p, s);
    }

    /** 将当前用户的一条抄送标记为已读。 */
    public Map<String, Object> markCcRead(long id) {
        db.requirePermission("erp:approval:task:read");
        int rows = repository.markCcRead(id, db.tenantId(), db.userId(), LocalDateTime.now());
        if (rows == 0) {
            throw BizException.notFound("approval.error.cc_not_found");
        }
        return Map.of("id", id, "read", true);
    }

    /** 分页查询当前用户的站内通知。 */
    public PageResult<Map<String, Object>> notifications(int page, int size, boolean unreadOnly) {
        db.requirePermission("erp:approval:task:read");
        int p = Math.max(page, 1);
        int s = Math.min(Math.max(size, 1), 100);
        long tenantId = db.tenantId();
        String userId = db.userId();
        long total = repository.countNotifications(tenantId, userId, unreadOnly);
        List<Map<String, Object>> items =
                repository.notificationItems(tenantId, userId, unreadOnly, s, (long) (p - 1) * s);
        return PageResult.of(items, total, p, s);
    }

    /** 将当前用户的一条通知标记为已读。 */
    public Map<String, Object> markNotificationRead(long id) {
        db.requirePermission("erp:approval:task:read");
        int rows = repository.markNotificationRead(id, db.tenantId(), db.userId(), LocalDateTime.now());
        if (rows == 0) {
            throw BizException.notFound("approval.error.notification_not_found");
        }
        return Map.of("id", id, "read", true);
    }

    /** 将当前用户的全部通知与抄送标记为已读。 */
    public Map<String, Object> markAllRead() {
        db.requirePermission("erp:approval:task:read");
        LocalDateTime now = LocalDateTime.now();
        long tenantId = db.tenantId();
        String userId = db.userId();
        int notifications = repository.markAllNotificationsRead(tenantId, userId, now);
        int cc = repository.markAllCcRead(tenantId, userId, now);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("notifications", notifications);
        result.put("cc", cc);
        return result;
    }

    /** 统计当前用户未读通知与未读抄送数量。 */
    public Map<String, Object> unreadCounts() {
        db.requirePermission("erp:approval:task:read");
        long tenantId = db.tenantId();
        String userId = db.userId();
        long notifications = repository.countUnreadNotifications(tenantId, userId);
        long cc = repository.countUnreadCc(tenantId, userId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("unreadNotifications", notifications);
        result.put("unreadCc", cc);
        return result;
    }
}
