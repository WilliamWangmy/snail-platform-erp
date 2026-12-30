package com.snail.erp.approval.application;

import com.snail.erp.approval.infrastructure.flowable.ApprovalEngineGateway;
import com.snail.erp.approval.infrastructure.persistence.repository.ApprovalCcRepository;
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

    private final ApprovalEngineGateway gateway;
    private final ApprovalDirectoryService directory;
    private final ApprovalOutboxService outbox;
    private final ObjectProvider<ApprovalAutomationService> automationProvider;
    private final ApprovalCcRepository ccRepository;

    public ApprovalCcService(ApprovalEngineGateway gateway, ApprovalDirectoryService directory,
                             ApprovalOutboxService outbox, ObjectProvider<ApprovalAutomationService> automationProvider,
                             ApprovalCcRepository ccRepository) {
        this.gateway = gateway;
        this.directory = directory;
        this.outbox = outbox;
        this.automationProvider = automationProvider;
        this.ccRepository = ccRepository;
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
                if (!ccRepository.exists(tenantId, instanceId, userId, nodeKey)) {
                    ccRepository.insert(ApprovalIds.next(), tenantId, instanceId, userId, userName, nodeKey,
                            LocalDateTime.now());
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
