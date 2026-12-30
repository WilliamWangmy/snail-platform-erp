package com.snail.erp.approval.infrastructure.persistence.repository;

import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalSmallMessageMapper;
import com.snail.erp.approval.infrastructure.persistence.row.ApprovalMessageCcItemRow;
import com.snail.erp.approval.infrastructure.persistence.row.ApprovalMessageNotificationRow;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;

/** 抄送与站内消息仓储：保留原始列名作为 Map 键，兼容既有接口契约。 */
@Repository
public class ApprovalMessageRepository {

    private final ApprovalSmallMessageMapper mapper;

    public ApprovalMessageRepository(ApprovalPersistence persistence) {
        this.mapper = persistence.mapper(ApprovalSmallMessageMapper.class);
    }

    /** 统计用户抄送数量。 */
    public long countCc(long tenantId, String userId, boolean unreadOnly) {
        Long total = mapper.countCc(tenantId, userId, unreadOnly);
        return total == null ? 0L : total;
    }

    /** 分页查询用户抄送列表，键为原始 snake_case 列名。 */
    public List<Map<String, Object>> ccItems(long tenantId, String userId, boolean unreadOnly, int limit, long offset) {
        List<ApprovalMessageCcItemRow> rows = mapper.selectCcPage(tenantId, userId, unreadOnly, limit, offset);
        List<Map<String, Object>> items = new ArrayList<>(rows.size());
        for (ApprovalMessageCcItemRow row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.id);
            item.put("instance_id", row.instanceId);
            item.put("user_id", row.userId);
            item.put("user_name", row.userName);
            item.put("node_key", row.nodeKey);
            item.put("read_at", row.readAt);
            item.put("created_at", row.createdAt);
            item.put("business_type", row.businessType);
            item.put("business_key", row.businessKey);
            item.put("business_title", row.businessTitle);
            item.put("instance_status", row.instanceStatus);
            items.add(item);
        }
        return items;
    }

    /** 标记单条抄送已读，返回受影响行数。 */
    public int markCcRead(long id, long tenantId, String userId, LocalDateTime now) {
        return mapper.markCcRead(id, tenantId, userId, now);
    }

    /** 统计用户站内通知数量。 */
    public long countNotifications(long tenantId, String userId, boolean unreadOnly) {
        Long total = mapper.countNotification(tenantId, userId, unreadOnly);
        return total == null ? 0L : total;
    }

    /** 分页查询用户通知列表，键为原始 snake_case 列名。 */
    public List<Map<String, Object>> notificationItems(long tenantId, String userId, boolean unreadOnly,
                                                       int limit, long offset) {
        List<ApprovalMessageNotificationRow> rows = mapper.selectNotificationPage(tenantId, userId, unreadOnly, limit, offset);
        List<Map<String, Object>> items = new ArrayList<>(rows.size());
        for (ApprovalMessageNotificationRow row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.id);
            item.put("channel", row.channel);
            item.put("type", row.type);
            item.put("title", row.title);
            item.put("content", row.content);
            item.put("ref_type", row.refType);
            item.put("ref_id", row.refId);
            item.put("read_at", row.readAt);
            item.put("status", row.status);
            item.put("sent_at", row.sentAt);
            item.put("created_at", row.createdAt);
            items.add(item);
        }
        return items;
    }

    /** 标记单条通知已读，返回受影响行数。 */
    public int markNotificationRead(long id, long tenantId, String userId, LocalDateTime now) {
        return mapper.markNotificationRead(id, tenantId, userId, now);
    }

    /** 标记用户全部未读通知已读，返回受影响行数。 */
    public int markAllNotificationsRead(long tenantId, String userId, LocalDateTime now) {
        return mapper.markAllNotificationsRead(tenantId, userId, now);
    }

    /** 标记用户全部未读抄送已读，返回受影响行数。 */
    public int markAllCcRead(long tenantId, String userId, LocalDateTime now) {
        return mapper.markAllCcRead(tenantId, userId, now);
    }

    /** 统计用户未读通知数量。 */
    public long countUnreadNotifications(long tenantId, String userId) {
        Long count = mapper.countUnreadNotifications(tenantId, userId);
        return count == null ? 0L : count;
    }

    /** 统计用户未读抄送数量。 */
    public long countUnreadCc(long tenantId, String userId) {
        Long count = mapper.countUnreadCc(tenantId, userId);
        return count == null ? 0L : count;
    }
}
