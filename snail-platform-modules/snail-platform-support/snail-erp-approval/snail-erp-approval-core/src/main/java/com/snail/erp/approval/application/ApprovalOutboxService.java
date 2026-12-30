package com.snail.erp.approval.application;

import com.snail.erp.approval.api.event.ApprovalEvent;
import com.snail.erp.approval.api.event.ApprovalOutcome;
import com.snail.erp.approval.api.spi.ApprovalEventDeliveryPort;
import com.snail.erp.approval.api.spi.ApprovalNotificationPort;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.util.JsonUtils;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/** 事务发件箱、站内消息与可选外部通道投递。 */
@Component
public class ApprovalOutboxService {

    private static final int MAX_RETRIES = 8;
    private static final int LEASE_SECONDS = 60;

    private final ApprovalJdbc store;
    private final ObjectProvider<List<ApprovalEventDeliveryPort>> deliveryPorts;
    private final ObjectProvider<List<ApprovalNotificationPort>> notificationPorts;

    public ApprovalOutboxService(ApprovalJdbc store,
                                 ObjectProvider<List<ApprovalEventDeliveryPort>> deliveryPorts,
                                 ObjectProvider<List<ApprovalNotificationPort>> notificationPorts) {
        this.store = store;
        this.deliveryPorts = deliveryPorts;
        this.notificationPorts = notificationPorts;
    }

    /** 登记领域事件（必须在业务事务内调用）。 */
    public String publish(long tenantId, String eventType, String aggregateType, String aggregateId, Map<String, Object> payload) {
        String eventId = UUID.randomUUID().toString();
        Map<String, Object> envelope = new java.util.LinkedHashMap<>();
        envelope.put("eventId", eventId);
        envelope.put("tenantId", tenantId);
        envelope.put("eventType", eventType);
        envelope.put("eventVersion", 1);
        envelope.put("aggregateType", aggregateType);
        envelope.put("aggregateId", aggregateId);
        envelope.put("traceId", payload.get("traceId"));
        envelope.put("occurredAt", Instant.now().toString());
        envelope.put("payload", payload);
        store.jdbc().update(
                "INSERT INTO erp_approval_outbox_event (id, tenant_id, event_id, event_type, event_version, aggregate_type, "
                        + "aggregate_id, payload_json, status, retry_count, created_at) VALUES (?, ?, ?, ?, 1, ?, ?, ?, 'NEW', 0, ?)",
                ApprovalIds.next(), tenantId, eventId, eventType, aggregateType, aggregateId,
                JsonUtils.toJson(envelope), Timestamp.valueOf(LocalDateTime.now()));
        return eventId;
    }

    /** 写站内通知，dedupKey 相同只保留一条。 */
    public void notify(long tenantId, String userId, String type, String title, String content,
                       String refType, String refId, String dedupKey) {
        if (userId == null || userId.isBlank()) {
            return;
        }
        Long exists = dedupKey == null ? 0L : store.jdbc().queryForObject(
                "SELECT COUNT(*) FROM erp_approval_notification WHERE tenant_id = ? AND dedup_key = ?",
                Long.class, tenantId, dedupKey);
        if (exists != null && exists > 0) {
            return;
        }
        store.jdbc().update(
                "INSERT INTO erp_approval_notification (id, tenant_id, user_id, channel, type, title, content, ref_type, "
                        + "ref_id, status, retry_count, dedup_key, created_at) VALUES (?, ?, ?, 'IN_APP', ?, ?, ?, ?, ?, 'PENDING', 0, ?, ?)",
                ApprovalIds.next(), tenantId, userId, type, title, content, refType, refId, dedupKey,
                Timestamp.valueOf(LocalDateTime.now()));
    }

    /** 管理员强制重试 Outbox 事件并同步投递一次。 */
    public Map<String, Object> retry(long id) {
        long tenantId = store.tenantId();
        Map<String, Object> row = loadInTenant(id, tenantId);
        if (row == null) {
            throw BizException.notFound("approval.error.outbox_not_found");
        }
        String owner = UUID.randomUUID().toString();
        LocalDateTime now = LocalDateTime.now();
        int claimed = store.jdbc().update(
                "UPDATE erp_approval_outbox_event SET status = 'PROCESSING', lease_owner = ?, lease_until = ?, next_retry_at = NULL "
                        + "WHERE id = ? AND tenant_id = ? AND (status <> 'PROCESSING' OR lease_until IS NULL OR lease_until < ?)",
                owner, Timestamp.valueOf(now.plusSeconds(LEASE_SECONDS)), id, tenantId, Timestamp.valueOf(now));
        if (claimed == 0) {
            throw BizException.conflict("approval.error.outbox_processing");
        }
        return deliver(id, row, owner);
    }

    /** 定时任务处理到期的 Outbox 事件，租约避免多实例重复投递。 */
    public int relayOutbox() {
        LocalDateTime now = LocalDateTime.now();
        List<Long> ids = store.jdbc().queryForList(
                "SELECT id FROM erp_approval_outbox_event WHERE "
                        + "((status IN ('NEW','FAILED') AND (next_retry_at IS NULL OR next_retry_at <= ?)) "
                        + "OR (status = 'PROCESSING' AND lease_until < ?)) ORDER BY created_at LIMIT 50",
                Long.class, Timestamp.valueOf(now), Timestamp.valueOf(now));
        int processed = 0;
        for (Long id : ids) {
            Map<String, Object> row = load(id);
            if (row == null) {
                continue;
            }
            String owner = UUID.randomUUID().toString();
            int claimed = store.jdbc().update(
                    "UPDATE erp_approval_outbox_event SET status = 'PROCESSING', lease_owner = ?, lease_until = ? WHERE id = ? "
                            + "AND (((status IN ('NEW','FAILED')) AND (next_retry_at IS NULL OR next_retry_at <= ?)) "
                            + "OR (status = 'PROCESSING' AND lease_until < ?))",
                    owner, Timestamp.valueOf(now.plusSeconds(LEASE_SECONDS)), id, Timestamp.valueOf(now), Timestamp.valueOf(now));
            if (claimed == 1) {
                deliver(id, row, owner);
                processed++;
            }
        }
        return processed;
    }

    /** 站内消息直接视为已投递，外部通道经 SPI 发送，失败按次数退避。 */
    public int relayNotifications() {
        List<Map<String, Object>> rows = store.jdbc().query(
                "SELECT id, tenant_id AS tenantId, user_id AS userId, channel, title, content, retry_count AS retryCount "
                        + "FROM erp_approval_notification WHERE status = 'PENDING' AND retry_count < ? ORDER BY created_at LIMIT 50",
                ApprovalRows::map, MAX_RETRIES);
        int processed = 0;
        for (Map<String, Object> row : rows) {
            long id = ((Number) row.get("id")).longValue();
            String channel = String.valueOf(row.get("channel"));
            boolean success = false;
            if ("IN_APP".equalsIgnoreCase(channel)) {
                success = true;
            } else {
                List<ApprovalNotificationPort> ports = notificationPorts.getIfAvailable();
                if (ports != null) {
                    for (ApprovalNotificationPort port : ports) {
                        try {
                            if (port.send(channel, String.valueOf(row.get("userId")), String.valueOf(row.get("title")),
                                    row.get("content") == null ? "" : String.valueOf(row.get("content")))) {
                                success = true;
                            }
                        } catch (RuntimeException ignored) {
                            // 单个通道失败不影响其他通道，稍后重试。
                        }
                    }
                }
            }
            if (success) {
                store.jdbc().update("UPDATE erp_approval_notification SET status = 'SENT', sent_at = ? WHERE id = ? AND status = 'PENDING'",
                        Timestamp.valueOf(LocalDateTime.now()), id);
            } else {
                int retries = ((Number) row.get("retryCount")).intValue() + 1;
                store.jdbc().update("UPDATE erp_approval_notification SET status = ?, retry_count = ? WHERE id = ? AND status = 'PENDING'",
                        retries >= MAX_RETRIES ? "DEAD" : "PENDING", retries, id);
            }
            processed++;
        }
        return processed;
    }

    private Map<String, Object> load(long id) {
        return store.jdbc().query(
                "SELECT id, tenant_id AS tenantId, event_id AS eventId, event_type AS eventType, "
                        + "aggregate_type AS aggregateType, aggregate_id AS aggregateId, payload_json AS payloadJson, "
                        + "status, retry_count AS retryCount FROM erp_approval_outbox_event WHERE id = ?",
                ApprovalRows::map, id).stream().findFirst().orElse(null);
    }

    private Map<String, Object> loadInTenant(long id, long tenantId) {
        return store.jdbc().query(
                "SELECT id, tenant_id AS tenantId, event_id AS eventId, event_type AS eventType, "
                        + "aggregate_type AS aggregateType, aggregate_id AS aggregateId, payload_json AS payloadJson, "
                        + "status, retry_count AS retryCount FROM erp_approval_outbox_event"
                        + " WHERE id = ? AND tenant_id = ?",
                ApprovalRows::map, id, tenantId).stream().findFirst().orElse(null);
    }

    private Map<String, Object> deliver(long id, Map<String, Object> row, String owner) {
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> envelope = JsonUtils.fromJson(String.valueOf(row.get("payloadJson")), Map.class);
            @SuppressWarnings("unchecked")
            Map<String, Object> payload = envelope.get("payload") instanceof Map<?, ?> map
                    ? (Map<String, Object>) map : Map.of();
            ApprovalEvent event = new ApprovalEvent(
                    String.valueOf(envelope.get("eventId")),
                    ((Number) envelope.get("tenantId")).longValue(),
                    String.valueOf(envelope.get("aggregateId")),
                    String.valueOf(payload.get("businessType")),
                    String.valueOf(payload.get("businessKey")),
                    payload.get("outcome") == null ? null : ApprovalOutcome.valueOf(String.valueOf(payload.get("outcome"))),
                    Instant.parse(String.valueOf(envelope.get("occurredAt"))),
                    envelope.get("eventVersion") instanceof Number number ? number.intValue() : 1,
                    envelope.get("traceId") == null ? null : String.valueOf(envelope.get("traceId")));
            List<ApprovalEventDeliveryPort> ports = deliveryPorts.getIfAvailable();
            if (ports != null) {
                for (ApprovalEventDeliveryPort port : ports) {
                    port.deliver(event);
                }
            }
            store.jdbc().update(
                    "UPDATE erp_approval_outbox_event SET status = 'SENT', sent_at = ?, next_retry_at = NULL, lease_owner = NULL, "
                            + "lease_until = NULL, last_error = NULL WHERE id = ? AND lease_owner = ?",
                    Timestamp.valueOf(LocalDateTime.now()), id, owner);
            row.put("status", "SENT");
            row.put("lastError", null);
        } catch (Exception ex) {
            int retries = ((Number) row.get("retryCount")).intValue() + 1;
            LocalDateTime next = LocalDateTime.now().plusSeconds(backoffSeconds(retries));
            String error = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            if (error.length() > 2000) {
                error = error.substring(0, 2000);
            }
            store.jdbc().update(
                    "UPDATE erp_approval_outbox_event SET status = ?, retry_count = ?, next_retry_at = ?, lease_owner = NULL, "
                            + "lease_until = NULL, last_error = ? WHERE id = ? AND lease_owner = ?",
                    retries >= MAX_RETRIES ? "DEAD" : "FAILED", retries, Timestamp.valueOf(next), error, id, owner);
            row.put("status", retries >= MAX_RETRIES ? "DEAD" : "FAILED");
            row.put("retryCount", retries);
            row.put("lastError", error);
        }
        return row;
    }

    private static long backoffSeconds(int retries) {
        return Math.min(3600, 5L * (1L << Math.min(retries, 8)));
    }
}
