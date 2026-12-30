package com.snail.erp.approval.application;

import com.snail.erp.approval.infrastructure.flowable.ApprovalEngineGateway;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * 节点抄送：流程进入用户任务时解析 BPMN 的 ccUsers/ccGroups，
 * 写入抄送台账并生成站内通知。实例、任务、用户与节点共同幂等去重。
 */
@Service
public class ApprovalCcService {

    private final ApprovalJdbc store;
    private final ApprovalEngineGateway gateway;
    private final ApprovalDirectoryService directory;
    private final ApprovalOutboxService outbox;
    private final ObjectProvider<ApprovalAutomationService> automationProvider;

    public ApprovalCcService(ApprovalJdbc store, ApprovalEngineGateway gateway, ApprovalDirectoryService directory,
                             ApprovalOutboxService outbox, ObjectProvider<ApprovalAutomationService> automationProvider) {
        this.store = store;
        this.gateway = gateway;
        this.directory = directory;
        this.outbox = outbox;
        this.automationProvider = automationProvider;
    }

    /** 为当前活动用户任务应用抄送配置；重复调用不会重复写抄送或通知。 */
    public void applyActiveNodeCc(long tenantId, long instanceId, String processInstanceId) {
        if (processInstanceId == null) {
            return;
        }
        List<Map<String, Object>> tasks = gateway.activeTasks(processInstanceId);
        if (tasks.isEmpty()) {
            return;
        }
        Map<String, Map<String, String>> nodes = automationProvider.getObject().nodeExtensions(tenantId, instanceId);
        for (Map<String, Object> task : tasks) {
            String taskId = String.valueOf(task.get("id"));
            String nodeKey = String.valueOf(task.get("taskDefinitionKey"));
            Map<String, String> attrs = nodes.get(nodeKey);
            if (attrs == null) {
                continue;
            }
            List<String> users = split(attrs.get("ccUsers"));
            List<String> groups = split(attrs.get("ccGroups"));
            if (users.isEmpty() && groups.isEmpty()) {
                continue;
            }
            Map<String, String> recipients = directory.resolveRecipients(users, groups);
            for (Map.Entry<String, String> recipient : recipients.entrySet()) {
                String userId = recipient.getKey();
                String userName = recipient.getValue();
                Long exists = store.jdbc().queryForObject(
                        "SELECT COUNT(*) FROM erp_approval_cc WHERE tenant_id = ? AND instance_id = ? AND user_id = ? AND node_key = ?",
                        Long.class, tenantId, instanceId, userId, nodeKey);
                if (exists == null || exists == 0) {
                    store.jdbc().update(
                            "INSERT INTO erp_approval_cc (id, tenant_id, instance_id, user_id, user_name, node_key, created_at) "
                                    + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                            ApprovalIds.next(), tenantId, instanceId, userId, userName, nodeKey,
                            Timestamp.valueOf(LocalDateTime.now()));
                }
                outbox.notify(tenantId, userId, "CC", "抄送审批：" + task.get("name"),
                        "您收到一条审批抄送", "INSTANCE", String.valueOf(instanceId),
                        "cc:" + instanceId + ":" + taskId + ":" + userId);
            }
        }
    }

    private static List<String> split(String value) {
        List<String> result = new ArrayList<>();
        if (value == null || value.isBlank()) {
            return result;
        }
        for (String part : value.split(",")) {
            String id = part.trim();
            if (!id.isEmpty() && !result.contains(id)) {
                result.add(id);
            }
        }
        return result;
    }
}
