package com.snail.erp.approval.application;

import com.snail.erp.approval.infrastructure.flowable.ApprovalEngineGateway;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * 用户任务超时扫描：按流程定义中的 approval:timeoutDuration / timeoutAction / timeoutMaxRemind
 * 执行提醒、自动通过、自动驳回或升级管理员。每个实例的动作在独立事务内完成。
 */
@Service
public class ApprovalTimeoutService {

    private final ApprovalJdbc store;
    private final ApprovalEngineGateway gateway;
    private final ApprovalAutomationService automation;
    private final ApprovalOutboxService outbox;
    private final ObjectProvider<ApprovalInstanceService> instancesProvider;
    private final String defaultAdminUserId;

    public ApprovalTimeoutService(ApprovalJdbc store, ApprovalEngineGateway gateway,
                                  ApprovalAutomationService automation, ApprovalOutboxService outbox,
                                  ObjectProvider<ApprovalInstanceService> instancesProvider,
                                  @Value("${snail.approval.empty-approver-admin-user-id:}") String defaultAdminUserId) {
        this.store = store;
        this.gateway = gateway;
        this.automation = automation;
        this.outbox = outbox;
        this.instancesProvider = instancesProvider;
        this.defaultAdminUserId = defaultAdminUserId;
    }

    /** 扫描运行中实例的到期用户任务，返回本次执行的动作数。 */
    public int scan() {
        List<Map<String, Object>> rows = store.jdbc().query(
                "SELECT id, tenant_id AS tenantId, process_instance_id AS processInstanceId, "
                        + "start_user_id AS startUserId FROM erp_approval_instance "
                        + "WHERE status = 'RUNNING' AND process_instance_id IS NOT NULL ORDER BY updated_at LIMIT 500",
                ApprovalRows::map);
        int actions = 0;
        for (Map<String, Object> row : rows) {
            try {
                actions += store.inTx(() -> processInstance(row));
            } catch (RuntimeException ex) {
                // 单个实例的超时处理失败不阻塞其他实例。
            }
        }
        return actions;
    }

    private int processInstance(Map<String, Object> row) {
        long tenantId = ((Number) row.get("tenantId")).longValue();
        long instanceId = ((Number) row.get("id")).longValue();
        String processInstanceId = String.valueOf(row.get("processInstanceId"));
        if (!gateway.isRunning(processInstanceId)) {
            return 0;
        }
        Map<String, Map<String, String>> nodes = automation.nodeExtensions(tenantId, instanceId);
        List<Map<String, Object>> tasks = gateway.activeTasks(processInstanceId);
        int actions = 0;
        for (Map<String, Object> task : tasks) {
            String taskId = String.valueOf(task.get("id"));
            String taskKey = String.valueOf(task.get("taskDefinitionKey"));
            Map<String, String> attrs = nodes.get(taskKey);
            if (attrs == null) {
                continue;
            }
            Duration duration = duration(attrs.get("timeoutDuration"));
            Object created = task.get("createTime");
            if (duration == null || !(created instanceof Date date)) {
                continue;
            }
            Instant due = date.toInstant().plus(duration);
            if (Instant.now().isBefore(due)) {
                continue;
            }
            if (pendingAdhoc(tenantId, taskId)) {
                continue;
            }
            String taskName = String.valueOf(task.get("name"));
            String action = attrs.getOrDefault("timeoutAction", "REMIND").trim().toUpperCase(Locale.ROOT);
            if (action.contains("REJECT")) {
                if (countRecords(tenantId, taskId, "TIMEOUT_REJECT") > 0) {
                    continue;
                }
                writeTimeoutRecord(tenantId, instanceId, taskId, taskKey, taskName, "TIMEOUT_REJECT", "任务超时自动驳回");
                ApprovalInstanceService instances = instancesProvider.getObject();
                gateway.deleteProcessInstance(processInstanceId, "任务超时自动驳回");
                instances.finalizeInstance(tenantId, instanceId, "REJECTED", "TIMEOUT_REJECT",
                        "任务超时自动驳回", "system", "系统");
                actions++;
                break;
            }
            if (action.contains("APPROVE")) {
                if (countRecords(tenantId, taskId, "TIMEOUT_APPROVE") > 0) {
                    continue;
                }
                writeTimeoutRecord(tenantId, instanceId, taskId, taskKey, taskName, "TIMEOUT_APPROVE", "任务超时自动通过");
                gateway.complete(taskId, Map.of("approvalAction", "APPROVE"));
                automation.advance(tenantId, instanceId, processInstanceId);
                actions++;
                break;
            }
            if (action.contains("ESCALATE") || action.contains("ADMIN")) {
                if (countRecords(tenantId, taskId, "TIMEOUT_ESCALATE") > 0
                        || defaultAdminUserId == null || defaultAdminUserId.isBlank()) {
                    continue;
                }
                gateway.setAssignee(taskId, defaultAdminUserId);
                writeTimeoutRecord(tenantId, instanceId, taskId, taskKey, taskName, "TIMEOUT_ESCALATE", "任务超时升级管理员");
                store.jdbc().update(
                        "UPDATE erp_approval_task_record SET target_user_id = ?, target_user_name = ? "
                                + "WHERE tenant_id = ? AND task_id = ? AND action = 'TIMEOUT_ESCALATE' AND target_user_id IS NULL",
                        defaultAdminUserId, defaultAdminUserId, tenantId, taskId);
                outbox.notify(tenantId, defaultAdminUserId, "TODO", "超时升级待办：" + taskName,
                        "任务超时已升级给您处理", "INSTANCE", String.valueOf(instanceId), "timeout-escalate:" + taskId);
                actions++;
                continue;
            }
            int maxRemind = parseInt(attrs.get("timeoutMaxRemind"), 1);
            if (maxRemind <= 0 || countRecords(tenantId, taskId, "TIMEOUT_REMIND") >= maxRemind) {
                continue;
            }
            LocalDateTime lastRemind = lastRecordTime(tenantId, taskId, "TIMEOUT_REMIND");
            LocalDateTime now = LocalDateTime.now();
            if (lastRemind != null && now.isBefore(lastRemind.plus(duration))) {
                continue;
            }
            String assignee = text(task.get("assignee"));
            if (assignee == null) {
                assignee = text(row.get("startUserId"));
            }
            if (assignee == null) {
                continue;
            }
            outbox.notify(tenantId, assignee, "REMIND", "审批超时提醒：" + taskName,
                    "您有一条审批任务已超时，请及时处理", "INSTANCE", String.valueOf(instanceId),
                    "timeout-remind:" + taskId + ":" + countRecords(tenantId, taskId, "TIMEOUT_REMIND"));
            writeTimeoutRecord(tenantId, instanceId, taskId, taskKey, taskName, "TIMEOUT_REMIND", "任务超时提醒");
            actions++;
        }
        return actions;
    }

    private void writeTimeoutRecord(long tenantId, long instanceId, String taskId, String taskKey, String taskName,
                                    String action, String comment) {
        instancesProvider.getObject().writeRecord(tenantId, instanceId, taskId, taskKey, taskName, action,
                "system", "系统", null, comment, null, null);
    }

    private boolean pendingAdhoc(long tenantId, String taskId) {
        Long count = store.jdbc().queryForObject(
                "SELECT COUNT(*) FROM erp_approval_adhoc_sign WHERE tenant_id = ? AND engine_task_id = ? AND status = 'PENDING'",
                Long.class, tenantId, taskId);
        return count != null && count > 0;
    }

    private long countRecords(long tenantId, String taskId, String action) {
        Long count = store.jdbc().queryForObject(
                "SELECT COUNT(*) FROM erp_approval_task_record WHERE tenant_id = ? AND task_id = ? AND action = ?",
                Long.class, tenantId, taskId, action);
        return count == null ? 0 : count;
    }

    private LocalDateTime lastRecordTime(long tenantId, String taskId, String action) {
        Timestamp value = store.jdbc().queryForObject(
                "SELECT MAX(created_at) FROM erp_approval_task_record WHERE tenant_id = ? AND task_id = ? AND action = ?",
                Timestamp.class, tenantId, taskId, action);
        return value == null ? null : value.toLocalDateTime();
    }

    private static Duration duration(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.trim();
        int slash = text.lastIndexOf('/');
        if (slash >= 0) {
            text = text.substring(slash + 1);
        }
        try {
            return Duration.parse(text);
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static int parseInt(String value, int fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static String text(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value);
    }
}
