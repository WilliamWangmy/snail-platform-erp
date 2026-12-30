package com.snail.erp.approval.application;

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

    public ApprovalMessageService(ApprovalJdbc db) {
        this.db = db;
    }

    /** 分页查询当前用户的抄送列表。 */
    public PageResult<Map<String, Object>> cc(int page, int size, boolean unreadOnly) {
        db.requirePermission("erp:approval:task:read");
        int p = Math.max(page, 1);
        int s = Math.min(Math.max(size, 1), 100);
        long tenantId = db.tenantId();
        String userId = db.userId();
        String where = " WHERE c.tenant_id = ? AND c.user_id = ?" + (unreadOnly ? " AND c.read_at IS NULL" : "");
        Long total = db.jdbc().queryForObject(
                "SELECT COUNT(*) FROM erp_approval_cc c" + where, Long.class, tenantId, userId);
        List<Map<String, Object>> items = db.jdbc().query(
                "SELECT c.id, c.instance_id, c.user_id, c.user_name, c.node_key, c.read_at, c.created_at,"
                        + " i.business_type, i.business_key, i.business_title, i.status AS instance_status"
                        + " FROM erp_approval_cc c JOIN erp_approval_instance i"
                        + " ON i.id = c.instance_id AND i.tenant_id = c.tenant_id"
                        + where + " ORDER BY c.created_at DESC LIMIT ? OFFSET ?",
                (rs, n) -> ApprovalRows.map(rs, n), tenantId, userId, s, (long) (p - 1) * s);
        return PageResult.of(items, total == null ? 0 : total, p, s);
    }

    /** 将当前用户的一条抄送标记为已读。 */
    public Map<String, Object> markCcRead(long id) {
        db.requirePermission("erp:approval:task:read");
        int rows = db.jdbc().update(
                "UPDATE erp_approval_cc SET read_at = COALESCE(read_at, ?) WHERE id = ? AND tenant_id = ? AND user_id = ?",
                LocalDateTime.now(), id, db.tenantId(), db.userId());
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
        String where = " WHERE tenant_id = ? AND user_id = ?" + (unreadOnly ? " AND read_at IS NULL" : "");
        Long total = db.jdbc().queryForObject(
                "SELECT COUNT(*) FROM erp_approval_notification" + where, Long.class, tenantId, userId);
        List<Map<String, Object>> items = db.jdbc().query(
                "SELECT id, channel, type, title, content, ref_type, ref_id, read_at, status, sent_at, created_at"
                        + " FROM erp_approval_notification" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (rs, n) -> ApprovalRows.map(rs, n), tenantId, userId, s, (long) (p - 1) * s);
        return PageResult.of(items, total == null ? 0 : total, p, s);
    }

    /** 将当前用户的一条通知标记为已读。 */
    public Map<String, Object> markNotificationRead(long id) {
        db.requirePermission("erp:approval:task:read");
        int rows = db.jdbc().update(
                "UPDATE erp_approval_notification SET read_at = COALESCE(read_at, ?) WHERE id = ? AND tenant_id = ? AND user_id = ?",
                LocalDateTime.now(), id, db.tenantId(), db.userId());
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
        int notifications = db.jdbc().update(
                "UPDATE erp_approval_notification SET read_at = ? WHERE tenant_id = ? AND user_id = ? AND read_at IS NULL",
                now, tenantId, userId);
        int cc = db.jdbc().update(
                "UPDATE erp_approval_cc SET read_at = ? WHERE tenant_id = ? AND user_id = ? AND read_at IS NULL",
                now, tenantId, userId);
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
        Long notifications = db.jdbc().queryForObject(
                "SELECT COUNT(*) FROM erp_approval_notification WHERE tenant_id = ? AND user_id = ? AND read_at IS NULL",
                Long.class, tenantId, userId);
        Long cc = db.jdbc().queryForObject(
                "SELECT COUNT(*) FROM erp_approval_cc WHERE tenant_id = ? AND user_id = ? AND read_at IS NULL",
                Long.class, tenantId, userId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("unreadNotifications", notifications == null ? 0 : notifications);
        result.put("unreadCc", cc == null ? 0 : cc);
        return result;
    }
}
