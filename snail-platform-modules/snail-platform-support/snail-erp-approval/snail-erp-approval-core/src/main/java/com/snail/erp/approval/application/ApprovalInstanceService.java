package com.snail.erp.approval.application;

import com.snail.erp.approval.api.client.ApprovalStartCommand;
import com.snail.erp.approval.api.client.ApprovalStartResult;
import com.snail.erp.approval.api.client.ApprovalStatusView;
import com.snail.erp.approval.api.client.ApprovalTerminateCommand;
import com.snail.erp.approval.api.client.ApprovalWithdrawCommand;
import com.snail.erp.approval.api.spi.ApprovalBusinessDataPort;
import com.snail.erp.approval.infrastructure.flowable.ApprovalEngineGateway;
import com.snail.erp.approval.infrastructure.persistence.repository.ApprovalInstanceRepository;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.util.JsonUtils;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/** 审批实例生命周期：发起、查询、轨迹、撤回、终止、催办与迁移。 */
@Service
public class ApprovalInstanceService {

    private final ApprovalJdbc store;
    private final ApprovalInstanceRepository repository;
    private final ApprovalVariablePolicy variablePolicy;
    private final ApprovalEngineGateway gateway;
    private final ApprovalOutboxService outbox;
    private final ObjectProvider<ApprovalBusinessDataPort> businessDataPort;
    private final ObjectProvider<ApprovalAutomationService> automationProvider;
    private final ApprovalDirectoryService directory;

    public ApprovalInstanceService(ApprovalJdbc store, ApprovalInstanceRepository repository,
                                   ApprovalVariablePolicy variablePolicy,
                                   ApprovalEngineGateway gateway, ApprovalOutboxService outbox,
                                   ObjectProvider<ApprovalBusinessDataPort> businessDataPort,
                                   ObjectProvider<ApprovalAutomationService> automationProvider,
                                   ApprovalDirectoryService directory) {
        this.store = store;
        this.repository = repository;
        this.variablePolicy = variablePolicy;
        this.gateway = gateway;
        this.outbox = outbox;
        this.businessDataPort = businessDataPort;
        this.automationProvider = automationProvider;
        this.directory = directory;
    }

    public ApprovalStartResult start(ApprovalStartCommand command) {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("businessType", command.businessType());
        input.put("businessKey", command.businessKey());
        input.put("businessTitle", command.businessTitle());
        input.put("modelKey", command.modelKey());
        input.put("definitionId", command.definitionId());
        input.put("idempotencyKey", command.idempotencyKey());
        input.put("variables", command.variables());
        input.put("formData", command.formData());
        input.put("subjectSnapshot", command.subjectSnapshot());
        Map<String, Object> result = start(input);
        return new ApprovalStartResult(String.valueOf(result.get("instanceId")),
                (String) result.get("processInstanceId"), (String) result.get("status"),
                Boolean.TRUE.equals(result.get("created")));
    }

    /** REST 发起入口。 */
    public Map<String, Object> start(Map<String, Object> input) {
        store.requirePermission("approval:instance:start");
        long tenantId = store.tenantId();
        String userId = store.userId();
        String userName = store.userName();
        String businessType = text(input.get("businessType"));
        String businessKey = text(input.get("businessKey"));
        String title = text(input.get("businessTitle"));
        String idempotencyKey = text(input.get("idempotencyKey"));
        if (businessType == null || businessType.length() > 128 || businessKey == null || businessKey.length() > 192) {
            throw BizException.badRequest("approval.error.business_required");
        }
        if (title == null || title.length() > 512) {
            throw BizException.badRequest("approval.error.title_required");
        }
        if (idempotencyKey != null && idempotencyKey.length() > 128) {
            throw BizException.badRequest("approval.error.idempotency_key");
        }
        Map<String, Object> variables = variablePolicy.validateAndCopy(mapValue(input.get("variables")));
        String formJson = jsonValue(input.get("formData"));
        if (formJson != null && formJson.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 256 * 1024) {
            throw BizException.badRequest("approval.error.form_size");
        }
        String subjectJson = text(input.get("subjectSnapshot"));
        if (subjectJson == null) {
            ApprovalBusinessDataPort port = businessDataPort.getIfAvailable();
            if (port != null) {
                Map<String, Object> subject = port.subjectSnapshot(businessType, businessKey);
                if (subject != null) {
                    subjectJson = JsonUtils.toJson(subject);
                }
            }
        }
        if (idempotencyKey != null) {
            Map<String, Object> existing = repository.findIdempotent(tenantId, idempotencyKey);
            if (existing != null) {
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("id", existing.get("id"));
                result.put("instanceId", String.valueOf(existing.get("id")));
                result.put("processInstanceId", existing.get("processInstanceId"));
                result.put("status", existing.get("status"));
                result.put("created", false);
                return result;
            }
        }
        Map<String, Object> duplicate = repository.findActiveDuplicate(tenantId, businessType, businessKey);
        if (duplicate != null) {
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("id", duplicate.get("id"));
            result.put("instanceId", String.valueOf(duplicate.get("id")));
            result.put("processInstanceId", duplicate.get("processInstanceId"));
            result.put("status", duplicate.get("status"));
            result.put("created", false);
            result.put("existing", true);
            return result;
        }
        String modelKey = text(input.get("modelKey"));
        Map<String, Object> model = null;
        Map<String, Object> definition;
        if (input.get("definitionId") != null) {
            definition = requireDefinition(tenantId, number(input.get("definitionId")));
        } else {
            if (modelKey == null) {
                throw BizException.badRequest("approval.error.model_required");
            }
            model = repository.findModel(tenantId, modelKey);
            if (model == null) {
                throw BizException.notFound("approval.error.model_not_found");
            }
            if (!"ACTIVE".equals(model.get("status")) || model.get("currentDefinitionId") == null) {
                throw BizException.conflict("approval.error.model_not_active");
            }
            definition = requireDefinition(tenantId, number(model.get("currentDefinitionId")));
        }
        if (!"ACTIVE".equals(definition.get("status")) || definition.get("processDefinitionId") == null) {
            throw BizException.conflict("approval.error.definition_not_active");
        }
        final String finalModelKey = model != null ? String.valueOf(model.get("modelKey")) : String.valueOf(definition.get("modelKey"));
        final String finalFormJson = formJson != null ? formJson
                : (model != null && model.get("formSchemaJson") != null ? String.valueOf(model.get("formSchemaJson"))
                : definition.get("formSchemaJson") == null ? null : String.valueOf(definition.get("formSchemaJson")));
        final String finalSubjectJson = subjectJson;
        final Map<String, Object> userVariables = variables;
        long instanceId = ApprovalIds.next();
        return store.inTx(() -> {
            LocalDateTime now = LocalDateTime.now();
            repository.insertRunningInstance(instanceId, tenantId, businessType, businessKey, businessKey, title,
                    finalModelKey, number(definition.get("id")), (int) number(definition.get("versionNo")), userId,
                    userName, now, JsonUtils.toJson(userVariables), finalSubjectJson, finalFormJson, idempotencyKey,
                    now, now);
            Map<String, Object> engineVariables = new LinkedHashMap<>(userVariables);
            engineVariables.put("initiator", userId);
            engineVariables.put("tenantId", tenantId);
            engineVariables.put("instanceId", String.valueOf(instanceId));
            engineVariables.put("businessType", businessType);
            engineVariables.put("businessKey", businessKey);
            String processInstanceId = gateway.start(String.valueOf(definition.get("processDefinitionId")),
                    String.valueOf(instanceId), engineVariables);
            repository.updateProcessInstanceId(tenantId, instanceId, processInstanceId, now);
            writeRecord(tenantId, instanceId, null, null, null, "START", userId, userName, null, null, null, null);
            String finalStatus = automationProvider.getObject().advance(tenantId, instanceId, processInstanceId);
            Map<String, Object> started = new LinkedHashMap<>();
            started.put("instanceId", String.valueOf(instanceId));
            started.put("businessType", businessType);
            started.put("businessKey", businessKey);
            started.put("startUserId", userId);
            started.put("status", finalStatus);
            outbox.publish(tenantId, "approval.instance.started", "INSTANCE", String.valueOf(instanceId), started);
            if ("RUNNING".equals(finalStatus)) {
                notifyCurrentTasks(tenantId, instanceId, processInstanceId);
            }
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("id", instanceId);
            result.put("instanceId", String.valueOf(instanceId));
            result.put("processInstanceId", processInstanceId);
            result.put("status", finalStatus);
            result.put("created", true);
            return result;
        });
    }

    /** 我发起的审批。 */
    public Map<String, Object> started(int page, int size, String status) {
        store.requirePermission("approval:instance:start");
        long tenantId = store.tenantId();
        int pageNo = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), 100);
        String statusFilter = status != null && !status.isBlank() ? status : null;
        long total = repository.countStarted(tenantId, store.userId(), statusFilter);
        List<Map<String, Object>> items = repository.selectStarted(tenantId, store.userId(), statusFilter,
                pageSize, (pageNo - 1) * pageSize);
        return page(items, total, pageNo, pageSize);
    }

    /** 实例详情（含轨迹、当前任务与流程图 XML）。 */
    public Map<String, Object> detail(long id) {
        store.requirePermission("approval:instance:read");
        long tenantId = store.tenantId();
        Map<String, Object> instance = requireInstance(tenantId, id);
        requireAccess(tenantId, instance);
        return detailMap(tenantId, instance);
    }

    /** 实例轨迹（历史活动、当前活动、台账与 BPMN）。 */
    public Map<String, Object> trace(long id) {
        store.requirePermission("approval:instance:read");
        long tenantId = store.tenantId();
        Map<String, Object> instance = requireInstance(tenantId, id);
        requireAccess(tenantId, instance);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("instanceId", String.valueOf(id));
        result.put("status", instance.get("status"));
        result.put("processInstanceId", instance.get("processInstanceId"));
        result.put("bpmnXml", repository.findBpmnXml(tenantId, number(instance.get("definitionId"))));
        String processInstanceId = text(instance.get("processInstanceId"));
        result.put("activities", processInstanceId == null ? List.of() : gateway.historicActivities(processInstanceId));
        // 已结束实例的运行时 execution 已清理，查询活动节点会抛 FlowableObjectNotFoundException，需先判运行态。
        boolean running = processInstanceId != null && gateway.isRunning(processInstanceId);
        result.put("activeActivityIds", running ? gateway.activeActivityIds(processInstanceId) : List.of());
        result.put("tasks", processInstanceId == null ? List.of() : gateway.activeTasks(processInstanceId));
        result.put("records", records(tenantId, id));
        result.put("cc", repository.findCcForTrace(tenantId, id));
        return result;
    }

    public ApprovalStatusView withdraw(ApprovalWithdrawCommand command) {
        withdraw(mapOf("instanceId", command.instanceId(), "reason", command.reason()));
        return status(command.instanceId());
    }

    /** 撤回（仅发起人）。 */
    public Map<String, Object> withdraw(Map<String, Object> input) {
        store.requirePermission("approval:instance:withdraw");
        long tenantId = store.tenantId();
        long id = number(input.get("instanceId"));
        Map<String, Object> instance = requireInstance(tenantId, id);
        if (!store.userId().equals(String.valueOf(instance.get("startUserId")))) {
            throw BizException.forbidden("approval.error.withdraw_not_starter");
        }
        ApprovalBusinessDataPort port = businessDataPort.getIfAvailable();
        if (port != null && !port.canWithdraw(String.valueOf(instance.get("businessType")), String.valueOf(instance.get("businessKey")))) {
            throw BizException.conflict("approval.error.withdraw_not_allowed");
        }
        String reason = text(input.get("reason"));
        return store.inTx(() -> {
            ensureRunning(instance);
            cancelProcess(instance, reason);
            finalizeInstance(tenantId, id, "WITHDRAWN", "WITHDRAW", reason, store.userId(), store.userName());
            writeRecord(tenantId, id, null, null, null, "WITHDRAW", store.userId(), store.userName(), null, reason, null, null);
            return statusMap(requireInstance(tenantId, id));
        });
    }

    public ApprovalStatusView terminate(ApprovalTerminateCommand command) {
        terminate(mapOf("instanceId", command.instanceId(), "reason", command.reason()));
        return status(command.instanceId());
    }

    /** 管理员终止。 */
    public Map<String, Object> terminate(Map<String, Object> input) {
        store.requirePermission("approval:admin:instance");
        long tenantId = store.tenantId();
        long id = number(input.get("instanceId"));
        Map<String, Object> instance = requireInstance(tenantId, id);
        String reason = text(input.get("reason"));
        if (reason == null) {
            throw BizException.badRequest("approval.error.reason_required");
        }
        return store.inTx(() -> {
            ensureRunning(instance);
            cancelProcess(instance, reason);
            finalizeInstance(tenantId, id, "TERMINATED", "ADMIN_TERMINATE", reason, store.userId(), store.userName());
            writeRecord(tenantId, id, null, null, null, "TERMINATE", store.userId(), store.userName(), null, reason, null, null);
            writeAdminLog(tenantId, "INSTANCE_TERMINATE", "INSTANCE", String.valueOf(id), Map.of("reason", reason));
            return statusMap(requireInstance(tenantId, id));
        });
    }

    /** 催办当前办理人。 */
    public Map<String, Object> notify(Map<String, Object> input) {
        store.requirePermission("approval:instance:notify");
        long tenantId = store.tenantId();
        long id = number(input.get("instanceId"));
        Map<String, Object> instance = requireInstance(tenantId, id);
        requireAccess(tenantId, instance);
        ensureRunning(instance);
        int count = notifyCurrentTasks(tenantId, id, String.valueOf(instance.get("processInstanceId")));
        outbox.publish(tenantId, "approval.task.reminded", "INSTANCE", String.valueOf(id),
                Map.of("instanceId", String.valueOf(id), "remindedCount", count));
        writeRecord(tenantId, id, null, null, null, "REMIND", store.userId(), store.userName(), null, "催办", null, null);
        return Map.of("notified", count);
    }

    /** 显式迁移实例到新版本（记录迁移台账与平台版本指针）。 */
    public Map<String, Object> migrate(long id, Map<String, Object> input) {
        store.requirePermission("approval:admin:instance");
        long tenantId = store.tenantId();
        Map<String, Object> instance = requireInstance(tenantId, id);
        ensureRunning(instance);
        long targetId = number(input.get("targetDefinitionId"));
        Map<String, Object> target = requireDefinition(tenantId, targetId);
        if (!"ACTIVE".equals(target.get("status"))) {
            throw BizException.conflict("approval.error.definition_not_active");
        }
        if (!String.valueOf(instance.get("modelKey")).equals(String.valueOf(target.get("modelKey")))) {
            throw BizException.badRequest("approval.error.migration_model_mismatch");
        }
        String reason = text(input.get("reason"));
        String targetProcessDefinitionId = text(target.get("processDefinitionId"));
        if (targetProcessDefinitionId == null) {
            throw BizException.conflict("approval.error.definition_not_deployed");
        }
        if (String.valueOf(instance.get("definitionId")).equals(String.valueOf(targetId))) {
            throw BizException.badRequest("approval.error.migration_same_definition");
        }
        String processInstanceId = text(instance.get("processInstanceId"));
        List<String> validationMessages = processInstanceId == null ? List.of("process instance is missing")
                : gateway.validateMigration(processInstanceId, targetProcessDefinitionId);
        if (validationMessages != null && !validationMessages.isEmpty()) {
            throw BizException.conflict("approval.error.migration_invalid");
        }
        return store.inTx(() -> {
            long migrationId = ApprovalIds.next();
            repository.insertMigrationRecord(migrationId, tenantId, id, number(instance.get("definitionId")),
                    targetId, (int) number(instance.get("definitionVersion")), (int) number(target.get("versionNo")),
                    store.userId(), reason,
                    JsonUtils.toJson(Map.of("targetProcessDefinitionId", targetProcessDefinitionId)),
                    LocalDateTime.now());
            gateway.migrate(processInstanceId, targetProcessDefinitionId);
            repository.updateDefinitionForMigration(tenantId, id, targetId, (int) number(target.get("versionNo")),
                    LocalDateTime.now());
            repository.markMigrationMigrated(migrationId, tenantId,
                    JsonUtils.toJson(Map.of("targetProcessDefinitionId", targetProcessDefinitionId, "result", "MIGRATED")));
            notifyCurrentTasks(tenantId, id, processInstanceId);
            Map<String, Object> migrateDetail = new LinkedHashMap<>();
            migrateDetail.put("fromDefinitionId", number(instance.get("definitionId")));
            migrateDetail.put("toDefinitionId", targetId);
            migrateDetail.put("reason", reason);
            writeAdminLog(tenantId, "INSTANCE_MIGRATE", "INSTANCE", String.valueOf(id), migrateDetail);
            return statusMap(requireInstance(tenantId, id));
        });
    }

    /** 结束审批实例（由任务服务在终态动作后调用）。 */
    public void finalizeInstance(long tenantId, long instanceId, String status, String finishAction,
                                 String reason, String operatorId, String operatorName) {
        Map<String, Object> instance = requireInstance(tenantId, instanceId);
        LocalDateTime now = LocalDateTime.now();
        int updated = repository.finalizeInstance(tenantId, instanceId, status, finishAction, reason, now, now);
        if (updated == 0) {
            return;
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("instanceId", String.valueOf(instanceId));
        payload.put("businessType", instance.get("businessType"));
        payload.put("businessKey", instance.get("businessKey"));
        payload.put("status", status);
        payload.put("outcome", status);
        payload.put("finishAction", finishAction);
        payload.put("reason", reason);
        payload.put("operatorId", operatorId);
        payload.put("operatorName", operatorName);
        payload.put("endedAt", Instant.now().toString());
        outbox.publish(tenantId, "approval.instance." + status.toLowerCase(java.util.Locale.ROOT),
                "INSTANCE", String.valueOf(instanceId), payload);
    }

    /** 给当前办理人写站内待办通知。 */
    public int notifyCurrentTasks(long tenantId, long instanceId, String processInstanceId) {
        if (processInstanceId == null) {
            return 0;
        }
        int count = 0;
        for (Map<String, Object> task : gateway.activeTasks(processInstanceId)) {
            String taskId = String.valueOf(task.get("id"));
            String assignee = text(task.get("assignee"));
            Set<String> recipients = new LinkedHashSet<>();
            if (assignee != null) {
                recipients.add(assignee);
            } else {
                Map<String, List<String>> identities = gateway.candidateIdentities(taskId);
                List<String> users = identities.getOrDefault("users", List.of());
                List<String> groups = identities.getOrDefault("groups", List.of());
                for (String user : users) {
                    if (user != null && !user.isBlank()) {
                        recipients.add(user);
                    }
                }
                if (!groups.isEmpty()) {
                    recipients.addAll(directory.resolveRecipients(List.of(), groups).keySet());
                }
            }
            for (String recipient : recipients) {
                outbox.notify(tenantId, recipient, "TODO", "待办审批：" + task.get("name"),
                        "您有一条新的审批待办", "INSTANCE", String.valueOf(instanceId),
                        "todo:" + taskId + ":" + recipient);
                count++;
            }
        }
        return count;
    }

    /** 读取租户内实例，不存在则抛出。 */
    public Map<String, Object> requireInstance(long tenantId, long id) {
        Map<String, Object> instance = repository.findInstance(tenantId, id);
        if (instance == null) {
            throw BizException.notFound("approval.error.instance_not_found");
        }
        return instance;
    }

    /** 读取租户内发布版本。 */
    public Map<String, Object> requireDefinition(long tenantId, long id) {
        Map<String, Object> row = repository.findDefinition(tenantId, id);
        if (row == null) {
            throw BizException.notFound("approval.error.definition_not_found");
        }
        return row;
    }

    private Map<String, Object> detailMap(long tenantId, Map<String, Object> instance) {
        long id = number(instance.get("id"));
        Map<String, Object> result = new LinkedHashMap<>(instance);
        String processInstanceId = text(instance.get("processInstanceId"));
        result.put("tasks", processInstanceId == null ? List.of() : gateway.activeTasks(processInstanceId));
        result.put("records", records(tenantId, id));
        result.put("cc", repository.findCcForDetail(tenantId, id));
        result.put("notifications", repository.findNotifications(tenantId, String.valueOf(id)));
        Map<String, Object> definition = repository.findDefinitionForm(tenantId, number(instance.get("definitionId")));
        result.put("bpmnXml", definition.get("bpmnXml"));
        result.put("formSchemaJson", instance.get("formSchemaJson") == null ? definition.get("formSchemaJson") : instance.get("formSchemaJson"));
        return result;
    }

    private List<Map<String, Object>> records(long tenantId, long instanceId) {
        return repository.findRecords(tenantId, instanceId);
    }

    private void requireAccess(long tenantId, Map<String, Object> instance) {
        if (!canAccess(tenantId, instance)) {
            throw BizException.forbidden("approval.error.instance_read_denied");
        }
    }

    /** 判断当前用户是否为实例发起人、管理员、参与人或抄送人。 */
    public boolean canAccess(long tenantId, Map<String, Object> instance) {
        if (instance == null) {
            return false;
        }
        String userId = store.userId();
        if (userId.equals(String.valueOf(instance.get("startUserId")))) {
            return true;
        }
        if (store.hasPermission("approval:admin:instance")) {
            return true;
        }
        long id = number(instance.get("id"));
        if (repository.countParticipant(tenantId, id, userId) > 0) {
            return true;
        }
        if (repository.countCcUser(tenantId, id, userId) > 0) {
            return true;
        }
        return false;
    }

    /** 写不可修改的动作台账。 */
    public void writeRecord(long tenantId, long instanceId, String taskId, String taskDefKey, String taskName,
                            String action, String operatorId, String operatorName, String targetUserId, String comment,
                            Map<String, Object> variables, String targetUserName) {
        LocalDateTime now = LocalDateTime.now();
        repository.insertTaskRecord(ApprovalIds.next(), tenantId, instanceId, taskId, taskDefKey, taskName, action,
                operatorId, operatorName, targetUserId, targetUserName,
                comment == null ? null : comment.substring(0, Math.min(comment.length(), 2048)),
                variables == null ? null : JsonUtils.toJson(variables), now, now);
    }

    private void cancelProcess(Map<String, Object> instance, String reason) {
        String processInstanceId = text(instance.get("processInstanceId"));
        if (processInstanceId != null && gateway.isRunning(processInstanceId)) {
            gateway.deleteProcessInstance(processInstanceId, reason == null ? "approval cancelled" : reason);
        }
    }

    private void ensureRunning(Map<String, Object> instance) {
        if (!"RUNNING".equals(instance.get("status"))) {
            throw BizException.conflict("approval.error.instance_not_running");
        }
    }

    private void writeAdminLog(long tenantId, String action, String targetType, String targetId, Object detail) {
        repository.insertAdminLog(ApprovalIds.next(), tenantId, store.userId(), action, targetType, targetId,
                JsonUtils.toJson(detail), LocalDateTime.now());
    }

    private static Map<String, Object> statusMap(Map<String, Object> instance) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", instance.get("id"));
        result.put("status", instance.get("status"));
        result.put("statusReason", instance.get("statusReason"));
        result.put("endTime", instance.get("endTime"));
        return result;
    }

    public ApprovalStatusView status(String instanceId) {
        long tenantId = store.tenantId();
        Map<String, Object> instance = requireInstance(tenantId, parseId(instanceId));
        requireAccess(tenantId, instance);
        String processInstanceId = text(instance.get("processInstanceId"));
        StringBuilder nodes = new StringBuilder();
        if (processInstanceId != null && "RUNNING".equals(instance.get("status"))) {
            for (Map<String, Object> task : gateway.activeTasks(processInstanceId)) {
                if (nodes.length() > 0) {
                    nodes.append(',');
                }
                nodes.append(task.get("name"));
            }
        }
        return new ApprovalStatusView(String.valueOf(instance.get("id")), String.valueOf(instance.get("businessType")),
                String.valueOf(instance.get("businessKey")), String.valueOf(instance.get("status")),
                text(instance.get("statusReason")), nodes.toString(), String.valueOf(instance.get("startUserId")),
                instant(instance.get("startTime")), instant(instance.get("endTime")));
    }

    private static Instant instant(Object value) {
        if (value instanceof LocalDateTime time) {
            return time.toInstant(java.time.ZoneOffset.systemDefault().getRules().getOffset(time));
        }
        if (value instanceof Instant instant) {
            return instant;
        }
        return null;
    }

    private static Map<String, Object> page(List<Map<String, Object>> items, Long total, int page, int size) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("total", total == null ? 0 : total);
        result.put("page", page);
        result.put("size", size);
        return result;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> mapValue(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    private static String jsonValue(Object value) {
        if (value == null) {
            return null;
        }
        return value instanceof String string ? string : JsonUtils.toJson(value);
    }

    private static Map<String, Object> mapOf(Object... pairs) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            result.put(String.valueOf(pairs[i]), pairs[i + 1]);
        }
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

    private static long parseId(String value) {
        try {
            return Long.parseLong(value);
        } catch (Exception ex) {
            throw BizException.badRequest("approval.error.id_invalid");
        }
    }
}
