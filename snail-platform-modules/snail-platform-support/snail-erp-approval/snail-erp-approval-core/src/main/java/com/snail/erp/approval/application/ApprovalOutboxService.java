package com.snail.erp.approval.application;

import com.snail.erp.approval.api.event.ApprovalEvent;
import com.snail.erp.approval.api.event.ApprovalOutcome;
import com.snail.erp.approval.api.spi.ApprovalEventDeliveryPort;
import com.snail.erp.approval.api.spi.ApprovalNotificationPort;
import com.snail.erp.approval.infrastructure.persistence.repository.ApprovalOutboxNotificationRepository;
import com.snail.erp.approval.infrastructure.persistence.repository.ApprovalOutboxRepository;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.util.JsonUtils;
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
    private final ApprovalOutboxRepository outboxRepository;
    private final ApprovalOutboxNotificationRepository notificationRepository;
    private final ObjectProvider<List<ApprovalEventDeliveryPort>> deliveryPorts;
    private final ObjectProvider<List<ApprovalNotificationPort>> notificationPorts;

    public ApprovalOutboxService(ApprovalJdbc store,
                                 ApprovalOutboxRepository outboxRepository,
                                 ApprovalOutboxNotificationRepository notificationRepository,
                                 ObjectProvider<List<ApprovalEventDeliveryPort>> deliveryPorts,
                                 ObjectProvider<List<ApprovalNotificationPort>> notificationPorts) {
        this.store = store;
        this.outboxRepository = outboxRepository;
        this.notificationRepository = notificationRepository;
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
        outboxRepository.insertEvent(ApprovalIds.next(), tenantId, eventId, eventType, 1, aggregateType, aggregateId,
                JsonUtils.toJson(envelope), "NEW", 0, LocalDateTime.now());
        return eventId;
    }

    /** 写站内通知，dedupKey 相同只保留一条。 */
    public void notify(long tenantId, String userId, String type, String title, String content,
                       String refType, String refId, String dedupKey) {
        if (userId == null || userId.isBlank()) {
            return;
        }
        if (dedupKey != null && notificationRepository.existsByDedupKey(tenantId, dedupKey)) {
            return;
        }
        notificationRepository.insertNotification(ApprovalIds.next(), tenantId, userId, "IN_APP", type, title,
                content, refType, refId, "PENDING", 0, dedupKey, LocalDateTime.now());
    }

    /** 管理员强制重试 Outbox 事件并同步投递一次。 */
    public Map<String, Object> retry(long id) {
        long tenantId = store.tenantId();
        Map<String, Object> row = outboxRepository.findByIdAndTenant(id, tenantId);
        if (row == null) {
            throw BizException.notFound("approval.error.outbox_not_found");
        }
        String owner = UUID.randomUUID().toString();
        LocalDateTime now = LocalDateTime.now();
        int claimed = outboxRepository.claimForRetry(id, tenantId, owner, now.plusSeconds(LEASE_SECONDS), now);
        if (claimed == 0) {
            throw BizException.conflict("approval.error.outbox_processing");
        }
        return deliver(id, row, owner);
    }

    /** 定时任务处理到期的 Outbox 事件，租约避免多实例重复投递。 */
    public int relayOutbox() {
        LocalDateTime now = LocalDateTime.now();
        List<Long> ids = outboxRepository.findDueEventIds(now);
        int processed = 0;
        for (Long id : ids) {
            Map<String, Object> row = outboxRepository.findById(id);
            if (row == null) {
                continue;
            }
            long tenantId = ((Number) row.get("tenantId")).longValue();
            String owner = UUID.randomUUID().toString();
            int claimed = outboxRepository.claimForRelay(id, tenantId, owner, now.plusSeconds(LEASE_SECONDS), now);
            if (claimed == 1) {
                deliver(id, row, owner);
                processed++;
            }
        }
        return processed;
    }

    /** 站内消息直接视为已投递，外部通道经 SPI 发送，失败按次数退避。 */
    public int relayNotifications() {
        List<Map<String, Object>> rows = notificationRepository.findPendingForRelay(MAX_RETRIES);
        int processed = 0;
        for (Map<String, Object> row : rows) {
            long id = ((Number) row.get("id")).longValue();
            long tenantId = ((Number) row.get("tenantId")).longValue();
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
                notificationRepository.markSent(id, tenantId, LocalDateTime.now());
            } else {
                int retries = ((Number) row.get("retryCount")).intValue() + 1;
                notificationRepository.markFailed(id, tenantId,
                        retries >= MAX_RETRIES ? "DEAD" : "PENDING", retries);
            }
            processed++;
        }
        return processed;
    }

    private Map<String, Object> deliver(long id, Map<String, Object> row, String owner) {
        long tenantId = ((Number) row.get("tenantId")).longValue();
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
            outboxRepository.markSent(id, tenantId, owner, LocalDateTime.now());
            row.put("status", "SENT");
            row.put("lastError", null);
        } catch (Exception ex) {
            int retries = ((Number) row.get("retryCount")).intValue() + 1;
            LocalDateTime next = LocalDateTime.now().plusSeconds(backoffSeconds(retries));
            String error = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            if (error.length() > 2000) {
                error = error.substring(0, 2000);
            }
            String status = retries >= MAX_RETRIES ? "DEAD" : "FAILED";
            outboxRepository.markFailed(id, tenantId, owner, status, retries, next, error);
            row.put("status", status);
            row.put("retryCount", retries);
            row.put("lastError", error);
        }
        return row;
    }

    private static long backoffSeconds(int retries) {
        return Math.min(3600, 5L * (1L << Math.min(retries, 8)));
    }
}
