package com.snail.erp.approval.application;

import com.snail.erp.approval.infrastructure.flowable.ApprovalEngineGateway;
import com.snail.erp.approval.infrastructure.persistence.repository.ApprovalAdhocSignRepository;
import com.snail.erp.approval.infrastructure.persistence.repository.ApprovalTaskRepository;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.util.JsonUtils;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/** 审批任务办理：待办、通过、驳回、退回、转办、委派、加签减签与批量操作。 */
@Service
public class ApprovalTaskService {

    private final ApprovalJdbc store;
    private final ApprovalTaskRepository taskRepository;
    private final ApprovalAdhocSignRepository adhocSignRepository;
    private final ApprovalEngineGateway gateway;
    private final ApprovalVariablePolicy variablePolicy;
    private final ApprovalInstanceService instances;
    private final ApprovalOutboxService outbox;
    private final ApprovalDirectoryService directory;
    private final ApprovalAutomationService automation;

    public ApprovalTaskService(ApprovalJdbc store, ApprovalTaskRepository taskRepository,
                               ApprovalAdhocSignRepository adhocSignRepository, ApprovalEngineGateway gateway,
                               ApprovalVariablePolicy variablePolicy, ApprovalInstanceService instances,
                               ApprovalOutboxService outbox, ApprovalDirectoryService directory,
                               ApprovalAutomationService automation) {
        this.store = store;
        this.taskRepository = taskRepository;
        this.adhocSignRepository = adhocSignRepository;
        this.gateway = gateway;
        this.variablePolicy = variablePolicy;
        this.instances = instances;
        this.outbox = outbox;
        this.directory = directory;
        this.automation = automation;
    }

    /** 我的待办，合并平台实例摘要。 */
    public Map<String, Object> todo(int page, int size, String keyword) {
        store.requirePermission("approval:task:read");
        long tenantId = store.tenantId();
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), 100);
        List<Map<String, Object>> items = new ArrayList<>();
        List<String> groups = directory.userGroupIds(store.userId());
        for (Map<String, Object> task : gateway.todoTasks(tenantId, store.userId(), groups, 1000)) {
            Map<String, Object> instance = instanceByProcess(tenantId, String.valueOf(task.get("processInstanceId")));
            if (instance == null || !"RUNNING".equals(instance.get("status"))) {
                continue;
            }
            Map<String, Object> row = new LinkedHashMap<>(task);
            row.put("instanceId", instance.get("id"));
            row.put("businessTitle", instance.get("businessTitle"));
            row.put("businessType", instance.get("businessType"));
            row.put("businessKey", instance.get("businessKey"));
            row.put("startUserName", instance.get("startUserName"));
            row.put("startTime", instance.get("startTime"));
            row.put("instanceStatus", instance.get("status"));
            if (keyword == null || keyword.isBlank()
                    || String.valueOf(row.get("taskName")).contains(keyword)
                    || String.valueOf(row.get("businessTitle")).contains(keyword)) {
                items.add(row);
            }
        }
        int from = Math.min((pageNo - 1) * pageSize, items.size());
        int to = Math.min(from + pageSize, items.size());
        return page(new ArrayList<>(items.subList(from, to)), (long) items.size(), pageNo, pageSize);
    }

    /** 我已办结的动作。 */
    public Map<String, Object> done(int page, int size, String keyword) {
        store.requirePermission("approval:task:read");
        long tenantId = store.tenantId();
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), 100);
        String operatorId = store.userId();
        long total = taskRepository.countDone(tenantId, operatorId, keyword);
        List<Map<String, Object>> items = taskRepository.selectDone(tenantId, operatorId, keyword,
                pageSize, (pageNo - 1) * pageSize);
        return page(items, total, pageNo, pageSize);
    }

    /** 待办/已办/我发起/未读角标。 */
    public Map<String, Object> counts() {
        store.requirePermission("approval:task:read");
        long tenantId = store.tenantId();
        String userId = store.userId();
        long done = taskRepository.countDoneBadge(tenantId, userId);
        long started = taskRepository.countRunningStarted(tenantId, userId);
        long unread = taskRepository.countUnreadNotifications(tenantId, userId);
        long unreadCc = taskRepository.countUnreadCc(tenantId, userId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("todo", gateway.todoTasks(tenantId, userId, directory.userGroupIds(userId), 1000).size());
        result.put("done", done);
        result.put("started", started);
        result.put("unreadMessages", unread);
        result.put("unreadCc", unreadCc);
        return result;
    }

    /** 当前办理人查看任务详情，附带平台实例摘要。 */
    public Map<String, Object> task(String taskId) {
        store.requirePermission("approval:task:read");
        Map<String, Object> task = requireTask(taskId);
        Map<String, Object> instance = instanceByProcess(store.tenantId(), String.valueOf(task.get("processInstanceId")));
        if (instance == null) {
            throw BizException.notFound("approval.error.instance_not_found");
        }
        ensureTaskAssignee(task);
        Map<String, Object> result = new LinkedHashMap<>(task);
        result.put("instanceId", instance.get("id"));
        result.put("businessType", instance.get("businessType"));
        result.put("businessKey", instance.get("businessKey"));
        result.put("businessTitle", instance.get("businessTitle"));
        result.put("startUserId", instance.get("startUserId"));
        result.put("startUserName", instance.get("startUserName"));
        result.put("startTime", instance.get("startTime"));
        result.put("instanceStatus", instance.get("status"));
        return result;
    }

    /** 下一节点预测；无法唯一判断时返回候选节点与 blockedReason。 */
    public Map<String, Object> nextNodes(String taskId, String targetNodeId) {
        store.requirePermission("approval:task:read");
        long tenantId = store.tenantId();
        Map<String, Object> task = gateway.findTask(taskId);
        if (task == null) {
            throw BizException.notFound("approval.error.task_not_found");
        }
        Map<String, Object> instance = requireTaskInstance(tenantId, task);
        ensureTaskAssignee(task);
        String xml = String.valueOf(taskRepository.findBpmnXml(tenantId, number(instance.get("definitionId"))));
        Map<String, Object> result = new LinkedHashMap<>();
        if (targetNodeId != null && !targetNodeId.isBlank()) {
            Element target = findElement(xml, targetNodeId);
            if (target == null) {
                throw BizException.badRequest("approval.error.target_node_not_found");
            }
            Map<String, Object> node = new LinkedHashMap<>();
            node.put("nodeId", targetNodeId);
            node.put("nodeName", target.getAttribute("name"));
            node.put("nodeType", localName(target));
            result.put("nodes", List.of(node));
            result.put("requireSelect", false);
            return result;
        }
        return predict(xml, String.valueOf(task.get("taskDefinitionKey")));
    }

    /** 签收任务。 */
    public Map<String, Object> claim(String taskId) {
        store.requirePermission("approval:task:claim");
        long tenantId = store.tenantId();
        String userId = store.userId();
        Map<String, Object> task = requireTask(taskId);
        Map<String, Object> instance = requireTaskInstance(tenantId, task);
        String assignee = text(task.get("assignee"));
        if (assignee != null) {
            if (!userId.equals(assignee)) {
                throw BizException.conflict("approval.error.task_already_claimed");
            }
        } else if (!gateway.isCandidateUser(tenantId, taskId, userId, directory.userGroupIds(userId))) {
            throw BizException.forbidden("approval.error.not_candidate");
        }
        gateway.claim(taskId, userId);
        instances.writeRecord(tenantId, number(instance.get("id")), taskId, String.valueOf(task.get("taskDefinitionKey")),
                String.valueOf(task.get("taskName")), "CLAIM", userId, store.userName(), null, null, null, null);
        return taskMap(instance, taskId, "CLAIMED");
    }

    /** 释放签收任务。 */
    public Map<String, Object> release(String taskId) {
        store.requirePermission("approval:task:claim");
        long tenantId = store.tenantId();
        Map<String, Object> task = requireTask(taskId);
        Map<String, Object> instance = requireTaskInstance(tenantId, task);
        String assignee = text(task.get("assignee"));
        if (assignee == null) {
            throw BizException.conflict("approval.error.task_not_claimed");
        }
        if (!assignee.equals(store.userId())) {
            throw BizException.forbidden("approval.error.task_not_assigned");
        }
        gateway.unclaim(taskId);
        instances.writeRecord(tenantId, number(instance.get("id")), taskId, String.valueOf(task.get("taskDefinitionKey")),
                String.valueOf(task.get("taskName")), "RELEASE", store.userId(), store.userName(), null, null, null, null);
        return taskMap(instance, taskId, "RELEASED");
    }

    /** 同意：先处理平台加签闸门，再完成引擎任务。 */
    public Map<String, Object> approve(String taskId, Map<String, Object> input) {
        store.requirePermission("approval:task:approve");
        long tenantId = store.tenantId();
        String userId = store.userId();
        String userName = store.userName();
        Map<String, Object> task = requireTask(taskId);
        Map<String, Object> instance = requireTaskInstance(tenantId, task);
        long instanceId = number(instance.get("id"));
        String comment = text(input == null ? null : input.get("comment"));
        Map<String, Object> variables = input != null && input.get("variables") instanceof Map<?, ?> map
                ? variablePolicy.validateAndCopy(castMap(map)) : Map.of();
        ensureTaskAssignee(task);
        claimIfUnassigned(task);
        Map<String, Object> signerPlan = pendingSignBySigner(tenantId, taskId, userId);
        if (signerPlan != null) {
            return signAdhoc(tenantId, instance, task, signerPlan, comment, variables);
        }
        Map<String, Object> pendingAfter = firstPendingSign(tenantId, taskId, "AFTER");
        if (pendingAfter != null) {
            return store.inTx(() -> {
                Map<String, Object> held = new LinkedHashMap<>();
                held.put("comment", comment == null ? "" : comment);
                held.put("variables", variables);
                held.put("operatorId", userId);
                held.put("operatorName", userName);
                adhocSignRepository.holdAfterSigns(tenantId, taskId, JsonUtils.toJson(held));
                gateway.setAssignee(taskId, String.valueOf(pendingAfter.get("signerUserId")));
                instances.writeRecord(tenantId, instanceId, taskId, String.valueOf(task.get("taskDefinitionKey")),
                        String.valueOf(task.get("taskName")), "ORIGINAL_FORWARD", userId, userName,
                        String.valueOf(pendingAfter.get("signerUserId")), comment, null, null);
                outbox.notify(tenantId, String.valueOf(pendingAfter.get("signerUserId")), "TODO", "待加签审批",
                        "您有一条加签待办", "INSTANCE", String.valueOf(instanceId), "adhoc:" + pendingAfter.get("id"));
                return taskMap(instance, taskId, "ADHOC_PENDING");
            });
        }
        return store.inTx(() -> {
            gateway.addComment(taskId, String.valueOf(task.get("processInstanceId")), comment == null ? "同意" : comment);
            Map<String, Object> engineVariables = new LinkedHashMap<>(variables);
            engineVariables.put("approvalAction", "APPROVE");
            gateway.complete(taskId, engineVariables);
            instances.writeRecord(tenantId, instanceId, taskId, String.valueOf(task.get("taskDefinitionKey")),
                    String.valueOf(task.get("taskName")), "APPROVE", userId, userName, null, comment, variables, null);
            String processInstanceId = String.valueOf(task.get("processInstanceId"));
            automation.advance(tenantId, instanceId, processInstanceId);
            Map<String, Object> refreshed = instances.requireInstance(tenantId, instanceId);
            if ("RUNNING".equals(refreshed.get("status"))) {
                instances.notifyCurrentTasks(tenantId, instanceId, processInstanceId);
                outbox.publish(tenantId, "approval.task.approved", "INSTANCE", String.valueOf(instanceId),
                        Map.of("instanceId", String.valueOf(instanceId), "taskId", taskId, "operatorId", userId));
                return taskMap(refreshed, taskId, "APPROVED_TASK");
            }
            instances.finalizeInstance(tenantId, instanceId, "APPROVED", "APPROVE", comment, userId, userName);
            refreshed = instances.requireInstance(tenantId, instanceId);
            return statusMap(tenantId, instanceId, String.valueOf(refreshed.get("status")));
        });
    }

    /** 驳回：默认整单终止。 */
    public Map<String, Object> reject(String taskId, Map<String, Object> input) {
        store.requirePermission("approval:task:reject");
        long tenantId = store.tenantId();
        String userId = store.userId();
        Map<String, Object> task = requireTask(taskId);
        Map<String, Object> instance = requireTaskInstance(tenantId, task);
        ensureTaskAssignee(task);
        claimIfUnassigned(task);
        String comment = text(input == null ? null : input.get("comment"));
        return store.inTx(() -> {
            long instanceId = number(instance.get("id"));
            gateway.addComment(taskId, String.valueOf(task.get("processInstanceId")), comment == null ? "驳回" : comment);
            instances.writeRecord(tenantId, instanceId, taskId, String.valueOf(task.get("taskDefinitionKey")),
                    String.valueOf(task.get("taskName")), "REJECT", userId, store.userName(), null, comment, null, null);
            cancelPendingSigns(tenantId, taskId);
            gateway.deleteProcessInstance(String.valueOf(task.get("processInstanceId")), "驳回: " + (comment == null ? "" : comment));
            instances.finalizeInstance(tenantId, instanceId, "REJECTED", "REJECT_TERMINATE", comment, userId, store.userName());
            return statusMap(tenantId, instanceId, "REJECTED");
        });
    }

    /** 退回指定节点。 */
    public Map<String, Object> returnTask(String taskId, Map<String, Object> input) {
        store.requirePermission("approval:task:reject");
        long tenantId = store.tenantId();
        Map<String, Object> task = requireTask(taskId);
        Map<String, Object> instance = requireTaskInstance(tenantId, task);
        ensureTaskAssignee(task);
        claimIfUnassigned(task);
        String targetNodeId = text(input == null ? null : input.get("targetNodeId"));
        String comment = text(input == null ? null : input.get("comment"));
        if (targetNodeId == null) {
            throw BizException.badRequest("approval.error.target_node_required");
        }
        String processInstanceId = String.valueOf(task.get("processInstanceId"));
        return store.inTx(() -> {
            long instanceId = number(instance.get("id"));
            cancelPendingSigns(tenantId, taskId);
            gateway.moveActivity(processInstanceId, String.valueOf(task.get("taskDefinitionKey")), targetNodeId);
            instances.writeRecord(tenantId, instanceId, taskId, String.valueOf(task.get("taskDefinitionKey")),
                    String.valueOf(task.get("taskName")), "RETURN", store.userId(), store.userName(), null, comment, null, null);
            automation.advance(tenantId, instanceId, processInstanceId);
            Map<String, Object> refreshed = instances.requireInstance(tenantId, instanceId);
            if ("RUNNING".equals(refreshed.get("status"))) {
                instances.notifyCurrentTasks(tenantId, instanceId, processInstanceId);
                outbox.publish(tenantId, "approval.task.returned", "INSTANCE", String.valueOf(instanceId),
                        Map.of("instanceId", String.valueOf(instanceId), "taskId", taskId, "targetNodeId", targetNodeId));
            }
            return taskMap(refreshed, taskId, "RETURNED");
        });
    }

    /** 转办。 */
    public Map<String, Object> transfer(String taskId, Map<String, Object> input) {
        store.requirePermission("approval:task:transfer");
        long tenantId = store.tenantId();
        String targetUserId = text(input == null ? null : input.get("targetUserId"));
        String targetUserName = text(input == null ? null : input.get("targetUserName"));
        String comment = text(input == null ? null : input.get("comment"));
        if (targetUserId == null) {
            throw BizException.badRequest("approval.error.target_user_required");
        }
        Map<String, Object> task = requireTask(taskId);
        Map<String, Object> instance = requireTaskInstance(tenantId, task);
        ensureTaskAssignee(task);
        claimIfUnassigned(task);
        return store.inTx(() -> {
            long instanceId = number(instance.get("id"));
            gateway.setAssignee(taskId, targetUserId);
            instances.writeRecord(tenantId, instanceId, taskId, String.valueOf(task.get("taskDefinitionKey")),
                    String.valueOf(task.get("taskName")), "TRANSFER", store.userId(), store.userName(),
                    targetUserId, comment, null, targetUserName);
            outbox.notify(tenantId, targetUserId, "TODO", "转办待办", "您收到一条转办审批",
                    "INSTANCE", String.valueOf(instanceId), "transfer:" + taskId + ":" + targetUserId);
            return taskMap(instance, taskId, "TRANSFERRED");
        });
    }

    /** 委派。 */
    public Map<String, Object> delegate(String taskId, Map<String, Object> input) {
        store.requirePermission("approval:task:delegate");
        long tenantId = store.tenantId();
        String targetUserId = text(input == null ? null : input.get("targetUserId"));
        String targetUserName = text(input == null ? null : input.get("targetUserName"));
        String comment = text(input == null ? null : input.get("comment"));
        if (targetUserId == null) {
            throw BizException.badRequest("approval.error.target_user_required");
        }
        Map<String, Object> task = requireTask(taskId);
        Map<String, Object> instance = requireTaskInstance(tenantId, task);
        ensureTaskAssignee(task);
        claimIfUnassigned(task);
        return store.inTx(() -> {
            long instanceId = number(instance.get("id"));
            gateway.delegateTask(taskId, targetUserId);
            instances.writeRecord(tenantId, instanceId, taskId, String.valueOf(task.get("taskDefinitionKey")),
                    String.valueOf(task.get("taskName")), "DELEGATE", store.userId(), store.userName(),
                    targetUserId, comment, null, targetUserName);
            outbox.notify(tenantId, targetUserId, "TODO", "委派待办", "您收到一条委派审批",
                    "INSTANCE", String.valueOf(instanceId), "delegate:" + taskId + ":" + targetUserId);
            return taskMap(instance, taskId, "DELEGATED");
        });
    }

    /** 被委派人提交处理结果，退回委派人确认。 */
    public Map<String, Object> resolve(String taskId, Map<String, Object> input) {
        store.requirePermission("approval:task:approve");
        long tenantId = store.tenantId();
        Map<String, Object> task = requireTask(taskId);
        Map<String, Object> instance = requireTaskInstance(tenantId, task);
        ensureTaskAssignee(task);
        claimIfUnassigned(task);
        String comment = text(input == null ? null : input.get("comment"));
        return store.inTx(() -> {
            long instanceId = number(instance.get("id"));
            String assignee = String.valueOf(task.get("assignee"));
            gateway.addComment(taskId, String.valueOf(task.get("processInstanceId")), comment == null ? "委派处理" : comment);
            gateway.resolveTask(taskId);
            instances.writeRecord(tenantId, instanceId, taskId, String.valueOf(task.get("taskDefinitionKey")),
                    String.valueOf(task.get("taskName")), "RESOLVE", store.userId(), store.userName(), null, comment, null, null);
            Map<String, Object> resolved = gateway.findTask(taskId);
            String owner = resolved == null ? null : text(resolved.get("assignee"));
            if (owner != null) {
                outbox.notify(tenantId, owner, "TODO", "委派已处理", assignee + " 已完成委派处理，请确认",
                        "INSTANCE", String.valueOf(instanceId), "resolve:" + taskId + ":" + owner);
            }
            return taskMap(instance, taskId, "RESOLVED");
        });
    }

    /** 加签：BEFORE 立即转交加签人，AFTER 在原办理人同意时转交加签人。 */
    public Map<String, Object> addSign(String taskId, Map<String, Object> input) {
        store.requirePermission("approval:task:add-sign");
        long tenantId = store.tenantId();
        Map<String, Object> task = requireTask(taskId);
        Map<String, Object> instance = requireTaskInstance(tenantId, task);
        ensureTaskAssignee(task);
        claimIfUnassigned(task);
        String signType = input != null && input.get("signType") != null ? String.valueOf(input.get("signType")).toUpperCase() : "BEFORE";
        if (!signType.equals("BEFORE") && !signType.equals("AFTER")) {
            throw BizException.badRequest("approval.error.sign_type");
        }
        String signerUserId = text(input == null ? null : input.get("signerUserId"));
        String signerName = text(input == null ? null : input.get("signerName"));
        if (signerUserId == null) {
            throw BizException.badRequest("approval.error.target_user_required");
        }
        if (signerUserId.equals(store.userId())) {
            throw BizException.badRequest("approval.error.sign_self");
        }
        String comment = text(input == null ? null : input.get("comment"));
        return store.inTx(() -> {
            long instanceId = number(instance.get("id"));
            long planId = ApprovalIds.next();
            adhocSignRepository.insertSign(planId, tenantId, instanceId, taskId,
                    task.get("taskDefinitionKey") == null ? null : String.valueOf(task.get("taskDefinitionKey")),
                    signType, signerUserId, signerName,
                    task.get("assignee") == null ? null : String.valueOf(task.get("assignee")),
                    comment, store.userId(), LocalDateTime.now());
            if ("BEFORE".equals(signType)) {
                Map<String, Object> first = firstPendingSign(tenantId, taskId, "BEFORE");
                if (first != null) {
                    gateway.setAssignee(taskId, String.valueOf(first.get("signerUserId")));
                    outbox.notify(tenantId, String.valueOf(first.get("signerUserId")), "TODO", "前加签待办",
                            "您有一条加签待办", "INSTANCE", String.valueOf(instanceId), "adhoc:" + first.get("id"));
                }
            }
            instances.writeRecord(tenantId, instanceId, taskId, String.valueOf(task.get("taskDefinitionKey")),
                    String.valueOf(task.get("taskName")), "ADD_SIGN", store.userId(), store.userName(), signerUserId, comment,
                    Map.of("signType", signType, "adhocSignId", String.valueOf(planId)), signerName);
            return taskMap(instance, taskId, "SIGN_ADDED");
        });
    }

    /** 减签：仅能撤销未完成的加签。 */
    public Map<String, Object> removeSign(Map<String, Object> input) {
        store.requirePermission("approval:task:remove-sign");
        long tenantId = store.tenantId();
        long planId = number(input.get("adhocSignId"));
        String taskId = text(input.get("taskId"));
        Map<String, Object> plan;
        if (planId > 0) {
            plan = adhocSignRepository.findPlanById(tenantId, planId);
        } else {
            plan = adhocSignRepository.findPendingPlan(tenantId, taskId, text(input.get("signerUserId")));
        }
        if (plan == null) {
            throw BizException.notFound("approval.error.adhoc_not_found");
        }
        if (!"PENDING".equals(plan.get("status"))) {
            throw BizException.conflict("approval.error.adhoc_not_pending");
        }
        return store.inTx(() -> {
            adhocSignRepository.cancelById(tenantId, number(plan.get("id")), LocalDateTime.now());
            String engineTaskId = String.valueOf(plan.get("taskId"));
            Map<String, Object> task = gateway.findTask(engineTaskId);
            if (task != null && String.valueOf(plan.get("signerUserId")).equals(String.valueOf(task.get("assignee")))) {
                Map<String, Object> next = firstPendingSign(tenantId, engineTaskId, null);
                gateway.setAssignee(engineTaskId, next != null ? String.valueOf(next.get("signerUserId"))
                        : String.valueOf(plan.get("originalOperatorId")));
            }
            long instanceId = number(plan.get("instanceId"));
            instances.writeRecord(tenantId, instanceId, engineTaskId, null, null, "REMOVE_SIGN",
                    store.userId(), store.userName(), String.valueOf(plan.get("signerUserId")), null, null, null);
            return taskMap(instances.requireInstance(tenantId, instanceId), engineTaskId, "SIGN_REMOVED");
        });
    }

    /** 任务相关意见（来自不可变台账），须为任务办理/候选人或实例参与方。 */
    public List<Map<String, Object>> comments(String taskId) {
        store.requirePermission("approval:task:read");
        long tenantId = store.tenantId();
        Map<String, Object> task = requireTask(taskId);
        Map<String, Object> instance = instanceByProcess(tenantId, String.valueOf(task.get("processInstanceId")));
        if (instance == null) {
            throw BizException.notFound("approval.error.instance_not_found");
        }
        boolean taskParty = isAssigneeOrCandidate(task);
        if (!taskParty && !instances.canAccess(tenantId, instance)) {
            throw BizException.forbidden("approval.error.task_not_assigned");
        }
        return taskRepository.selectComments(tenantId, taskId);
    }

    /** 批量同意。 */
    public Map<String, Object> batchApprove(Map<String, Object> input) {
        store.requirePermission("approval:task:batch");
        return batch(input, true);
    }

    /** 批量驳回。 */
    public Map<String, Object> batchReject(Map<String, Object> input) {
        store.requirePermission("approval:task:batch");
        return batch(input, false);
    }

    private Map<String, Object> batch(Map<String, Object> input, boolean approve) {
        List<?> raw = input != null && input.get("taskIds") instanceof List<?> list ? list : List.of();
        if (raw.isEmpty() || raw.size() > 100) {
            throw BizException.badRequest("approval.error.batch_ids");
        }
        String comment = text(input.get("comment"));
        List<Map<String, Object>> results = new ArrayList<>();
        List<Map<String, Object>> errors = new ArrayList<>();
        for (Object item : raw) {
            String taskId = String.valueOf(item);
            try {
                Map<String, Object> result = approve ? approve(taskId, Map.of("comment", comment == null ? "" : comment))
                        : reject(taskId, Map.of("comment", comment == null ? "" : comment));
                results.add(Map.of("taskId", taskId, "result", result));
            } catch (RuntimeException ex) {
                errors.add(Map.of("taskId", taskId, "message", ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage()));
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("successCount", results.size());
        result.put("failureCount", errors.size());
        result.put("results", results);
        result.put("errors", errors);
        return result;
    }

    private Map<String, Object> signAdhoc(long tenantId, Map<String, Object> instance, Map<String, Object> task,
                                          Map<String, Object> plan, String comment, Map<String, Object> variables) {
        return store.inTx(() -> {
            long instanceId = number(instance.get("id"));
            String taskId = String.valueOf(task.get("taskId"));
            String signType = text(plan.get("signType"));
            LocalDateTime finishedAt = LocalDateTime.now();
            int changed;
            if ("AFTER".equals(signType)) {
                // 后加签保留原办理人的意见与变量，由最后一位加签人通过后系统代原办理人完成。
                changed = adhocSignRepository.approveAfter(tenantId, number(plan.get("id")), finishedAt);
            } else {
                changed = adhocSignRepository.approveBefore(tenantId, number(plan.get("id")), comment,
                        variables.isEmpty() ? null : JsonUtils.toJson(variables), finishedAt);
            }
            if (changed == 0) {
                throw BizException.conflict("approval.error.adhoc_not_pending");
            }
            Map<String, Object> next = firstPendingSign(tenantId, taskId, null);
            instances.writeRecord(tenantId, instanceId, taskId, String.valueOf(task.get("taskDefinitionKey")),
                    String.valueOf(task.get("taskName")), "ADHOC_APPROVE", store.userId(), store.userName(),
                    next != null ? String.valueOf(next.get("signerUserId")) : null, comment, variables, null);
            if (next != null) {
                gateway.setAssignee(taskId, String.valueOf(next.get("signerUserId")));
                outbox.notify(tenantId, String.valueOf(next.get("signerUserId")), "TODO", "加签待办",
                        "您有一条加签待办", "INSTANCE", String.valueOf(instanceId), "adhoc:" + next.get("id"));
                return taskMap(instance, taskId, "ADHOC_APPROVED");
            }
            if (!"AFTER".equals(signType)) {
                String originalOperator = text(plan.get("originalOperatorId"));
                if (originalOperator != null) {
                    gateway.setAssignee(taskId, originalOperator);
                }
                return taskMap(instance, taskId, "ADHOC_APPROVED");
            }
            return completeHeldApproval(tenantId, instanceId, instance, task, plan);
        });
    }

    /** 后加签全部通过：使用原办理人暂存的意见和变量代为完成引擎任务。 */
    private Map<String, Object> completeHeldApproval(long tenantId, long instanceId, Map<String, Object> instance,
                                                     Map<String, Object> task, Map<String, Object> plan) {
        String taskId = String.valueOf(task.get("taskId"));
        String processInstanceId = String.valueOf(task.get("processInstanceId"));
        Map<String, Object> held = Map.of();
        String rawHeld = text(plan.get("heldVariablesJson"));
        if (rawHeld != null) {
            try {
                Map<?, ?> parsed = JsonUtils.fromJson(rawHeld, Map.class);
                if (parsed != null) {
                    held = castMap(parsed);
                }
            } catch (RuntimeException ignored) {
                held = Map.of();
            }
        }
        Map<String, Object> originalVariables = held.get("variables") instanceof Map<?, ?> map
                ? castMap(map) : Map.of();
        String originalComment = text(held.get("comment"));
        String originalOperator = text(held.get("operatorId"));
        String originalOperatorName = text(held.get("operatorName"));
        if (originalOperator == null) {
            originalOperator = text(plan.get("originalOperatorId"));
            originalOperatorName = null;
        }
        String finalComment = originalComment == null || originalComment.isBlank() ? "同意" : originalComment;
        gateway.addComment(taskId, processInstanceId, finalComment);
        Map<String, Object> engineVariables = new LinkedHashMap<>(originalVariables);
        engineVariables.put("approvalAction", "APPROVE");
        gateway.complete(taskId, engineVariables);
        instances.writeRecord(tenantId, instanceId, taskId, String.valueOf(task.get("taskDefinitionKey")),
                String.valueOf(task.get("taskName")), "APPROVE", originalOperator, originalOperatorName, null,
                originalComment, originalVariables, null);
        automation.advance(tenantId, instanceId, processInstanceId);
        Map<String, Object> refreshed = instances.requireInstance(tenantId, instanceId);
        if ("RUNNING".equals(refreshed.get("status"))) {
            instances.notifyCurrentTasks(tenantId, instanceId, processInstanceId);
            outbox.publish(tenantId, "approval.task.approved", "INSTANCE", String.valueOf(instanceId),
                    Map.of("instanceId", String.valueOf(instanceId), "taskId", taskId,
                            "operatorId", originalOperator == null ? "" : originalOperator));
            return taskMap(refreshed, taskId, "APPROVED_TASK");
        }
        instances.finalizeInstance(tenantId, instanceId, "APPROVED", "APPROVE", originalComment,
                originalOperator, originalOperatorName);
        refreshed = instances.requireInstance(tenantId, instanceId);
        return statusMap(tenantId, instanceId, String.valueOf(refreshed.get("status")));
    }

    private Map<String, Object> pendingSignBySigner(long tenantId, String taskId, String userId) {
        return adhocSignRepository.findPendingBySigner(tenantId, taskId, userId);
    }

    private Map<String, Object> firstPendingSign(long tenantId, String taskId, String signType) {
        return adhocSignRepository.findFirstPending(tenantId, taskId, signType);
    }

    private void cancelPendingSigns(long tenantId, String taskId) {
        adhocSignRepository.cancelPending(tenantId, taskId, LocalDateTime.now());
    }

    private void ensureTaskAssignee(Map<String, Object> task) {
        if (!isAssigneeOrCandidate(task)) {
            throw BizException.forbidden("approval.error.task_not_assigned");
        }
    }

    private boolean isAssigneeOrCandidate(Map<String, Object> task) {
        String assignee = text(task.get("assignee"));
        if (assignee != null) {
            return assignee.equals(store.userId());
        }
        return gateway.isCandidateUser(store.tenantId(), String.valueOf(task.get("taskId")),
                store.userId(), directory.userGroupIds(store.userId()));
    }

    /** 未签收的候选任务在提交办理动作时自动签收，后续动作均以当前操作人留痕。 */
    private void claimIfUnassigned(Map<String, Object> task) {
        if (text(task.get("assignee")) == null) {
            gateway.claim(String.valueOf(task.get("taskId")), store.userId());
            task.put("assignee", store.userId());
        }
    }

    private Map<String, Object> requireTask(String taskId) {
        Map<String, Object> task = gateway.findTask(taskId);
        if (task == null) {
            throw BizException.notFound("approval.error.task_not_found");
        }
        return task;
    }

    private Map<String, Object> requireTaskInstance(long tenantId, Map<String, Object> task) {
        Map<String, Object> instance = instanceByProcess(tenantId, String.valueOf(task.get("processInstanceId")));
        if (instance == null) {
            throw BizException.notFound("approval.error.instance_not_found");
        }
        if (!"RUNNING".equals(instance.get("status"))) {
            throw BizException.conflict("approval.error.instance_not_running");
        }
        return instance;
    }

    private Map<String, Object> instanceByProcess(long tenantId, String processInstanceId) {
        return taskRepository.findInstanceByProcess(tenantId, processInstanceId);
    }

    private Map<String, Object> taskMap(Map<String, Object> instance, String taskId, String action) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("taskId", taskId);
        result.put("instanceId", instance.get("id"));
        result.put("status", instance.get("status"));
        result.put("action", action);
        return result;
    }

    private Map<String, Object> statusMap(long tenantId, long instanceId, String status) {
        Map<String, Object> instance = instances.requireInstance(tenantId, instanceId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("instanceId", instance.get("id"));
        result.put("status", status == null ? instance.get("status") : status);
        return result;
    }

    private Map<String, Object> predict(String xml, String currentNodeId) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            Document document = factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            Map<String, Element> elements = new LinkedHashMap<>();
            Map<String, List<Element>> outgoing = new LinkedHashMap<>();
            NodeList nodes = document.getElementsByTagNameNS("*", "*");
            for (int i = 0; i < nodes.getLength(); i++) {
                Element element = (Element) nodes.item(i);
                String id = element.getAttribute("id");
                if (!id.isBlank()) {
                    elements.put(id, element);
                }
                if ("sequenceFlow".equals(localName(element))) {
                    outgoing.computeIfAbsent(element.getAttribute("sourceRef"), key -> new ArrayList<>()).add(element);
                }
            }
            List<Map<String, Object>> nextNodes = new ArrayList<>();
            Set<String> visited = new HashSet<>();
            boolean requireSelect = false;
            Element current = elements.get(currentNodeId);
            if (current == null) {
                result.put("nodes", List.of());
                result.put("requireSelect", false);
                result.put("blockedReason", "当前任务节点不在流程定义中");
                return result;
            }
            List<Element> queue = new ArrayList<>();
            for (Element flow : outgoing.getOrDefault(currentNodeId, List.of())) {
                Element target = elements.get(flow.getAttribute("targetRef"));
                if (target != null) {
                    queue.add(target);
                }
            }
            while (!queue.isEmpty()) {
                Element element = queue.remove(0);
                String id = element.getAttribute("id");
                if (!visited.add(id)) {
                    continue;
                }
                String type = localName(element);
                if ("userTask".equals(type) || "endEvent".equals(type) || "serviceTask".equals(type)) {
                    Map<String, Object> node = new LinkedHashMap<>();
                    node.put("nodeId", id);
                    node.put("nodeName", element.getAttribute("name").isBlank() ? id : element.getAttribute("name"));
                    node.put("nodeType", type);
                    nextNodes.add(node);
                } else if (type.endsWith("Gateway")) {
                    List<Element> flows = outgoing.getOrDefault(id, List.of());
                    boolean conditional = flows.stream().anyMatch(flow -> {
                        NodeList children = flow.getElementsByTagNameNS("*", "conditionExpression");
                        return children.getLength() > 0;
                    });
                    if (type.equals("exclusiveGateway") && (conditional || flows.size() > 1)) {
                        requireSelect = true;
                    }
                    for (Element flow : flows) {
                        Element target = elements.get(flow.getAttribute("targetRef"));
                        if (target != null && nextNodes.size() < 50) {
                            queue.add(target);
                        }
                    }
                }
            }
            result.put("nodes", nextNodes);
            result.put("requireSelect", requireSelect);
            if (nextNodes.isEmpty()) {
                result.put("blockedReason", "未找到下一节点");
            } else if (requireSelect) {
                result.put("blockedReason", "存在条件分支，需要选择目标节点");
            }
            return result;
        } catch (Exception ex) {
            result.put("nodes", List.of());
            result.put("requireSelect", false);
            result.put("blockedReason", "流程预测失败");
            return result;
        }
    }

    private static Element findElement(String xml, String id) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            Document document = factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            NodeList all = document.getElementsByTagNameNS("*", "*");
            for (int i = 0; i < all.getLength(); i++) {
                Element element = (Element) all.item(i);
                if (id.equals(element.getAttribute("id"))) {
                    return element;
                }
            }
        } catch (Exception ignored) {
            return null;
        }
        return null;
    }

    private static String localName(Element element) {
        return element.getLocalName() == null ? element.getNodeName() : element.getLocalName();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Map<?, ?> map) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() != null) {
                result.put(String.valueOf(entry.getKey()), entry.getValue());
            }
        }
        return result;
    }

    private static Map<String, Object> page(List<Map<String, Object>> items, Long total, int page, int size) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("total", total == null ? 0 : total);
        result.put("page", page);
        result.put("size", size);
        return result;
    }

    private static String text(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value);
    }

    private static long number(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (Exception ex) {
            return -1;
        }
    }
}
