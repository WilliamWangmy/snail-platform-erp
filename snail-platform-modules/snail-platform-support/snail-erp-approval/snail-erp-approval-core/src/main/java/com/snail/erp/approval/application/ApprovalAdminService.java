package com.snail.erp.approval.application;

import com.snail.erp.approval.infrastructure.flowable.ApprovalEngineGateway;
import com.snail.erp.approval.infrastructure.persistence.po.AdminLogPo;
import com.snail.erp.approval.infrastructure.persistence.po.DefinitionPo;
import com.snail.erp.approval.infrastructure.persistence.po.RemoteServicePo;
import com.snail.erp.approval.infrastructure.persistence.po.TenantConfigPo;
import com.snail.erp.approval.infrastructure.persistence.repository.ApprovalAdminAuditRepository;
import com.snail.erp.approval.infrastructure.persistence.repository.ApprovalAdminDefinitionRepository;
import com.snail.erp.approval.infrastructure.persistence.repository.ApprovalAdminInstanceRepository;
import com.snail.erp.approval.infrastructure.persistence.repository.ApprovalAdminOutboxRepository;
import com.snail.erp.approval.infrastructure.persistence.repository.ApprovalAdminRemoteServiceRepository;
import com.snail.erp.approval.infrastructure.persistence.repository.ApprovalAdminTenantConfigRepository;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.util.JsonUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 审批管理端服务：流程定义、在途实例、作业、审计、租户配置与远程服务注册。
 */
@Service
public class ApprovalAdminService {

    private final ApprovalJdbc db;
    private final ApprovalEngineGateway gateway;
    private final ApprovalOutboxService outbox;
    private final ApprovalAdminDefinitionRepository definitionRepository;
    private final ApprovalAdminInstanceRepository instanceRepository;
    private final ApprovalAdminOutboxRepository outboxRepository;
    private final ApprovalAdminAuditRepository auditRepository;
    private final ApprovalAdminTenantConfigRepository tenantConfigRepository;
    private final ApprovalAdminRemoteServiceRepository remoteServiceRepository;

    public ApprovalAdminService(ApprovalJdbc db, ApprovalEngineGateway gateway, ApprovalOutboxService outbox,
                               ApprovalAdminDefinitionRepository definitionRepository,
                               ApprovalAdminInstanceRepository instanceRepository,
                               ApprovalAdminOutboxRepository outboxRepository,
                               ApprovalAdminAuditRepository auditRepository,
                               ApprovalAdminTenantConfigRepository tenantConfigRepository,
                               ApprovalAdminRemoteServiceRepository remoteServiceRepository) {
        this.db = db;
        this.gateway = gateway;
        this.outbox = outbox;
        this.definitionRepository = definitionRepository;
        this.instanceRepository = instanceRepository;
        this.outboxRepository = outboxRepository;
        this.auditRepository = auditRepository;
        this.tenantConfigRepository = tenantConfigRepository;
        this.remoteServiceRepository = remoteServiceRepository;
    }

    /** 分页查询流程定义。 */
    public PageResult<Map<String, Object>> definitions(int page, int size, String keyword, String status) {
        db.requirePermission("erp:approval:admin:definition");
        int p = Math.max(page, 1);
        int s = Math.min(Math.max(size, 1), 100);
        long tenantId = db.tenantId();
        return definitionRepository.page(tenantId, keyword, status, p, s);
    }

    /** 查询流程定义 BPMN XML。 */
    public Map<String, Object> definitionXml(long id) {
        db.requirePermission("erp:approval:admin:definition");
        DefinitionPo row = requireDefinition(id);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id);
        result.put("modelKey", row.modelKey);
        result.put("versionNo", row.versionNo);
        result.put("status", row.status);
        result.put("bpmnXml", row.bpmnXml);
        return result;
    }

    /** 挂起或激活流程定义及其在途实例。 */
    public Map<String, Object> setDefinitionStatus(long id, boolean active) {
        db.requirePermission("erp:approval:admin:definition");
        long tenantId = db.tenantId();
        DefinitionPo row = requireDefinition(id);
        String processDefinitionId = row.processDefinitionId;
        if (processDefinitionId == null || processDefinitionId.isBlank()) {
            throw BizException.conflict("approval.error.definition_not_deployed");
        }
        if (active) {
            gateway.activateProcessDefinition(processDefinitionId);
        } else {
            gateway.suspendProcessDefinition(processDefinitionId);
        }
        String status = active ? "ACTIVE" : "SUSPENDED";
        definitionRepository.updateStatus(tenantId, id, status);
        writeAdminLog(tenantId, active ? "ACTIVATE_DEFINITION" : "SUSPEND_DEFINITION", "DEFINITION",
                String.valueOf(id), Map.of("status", status), null);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id);
        result.put("status", status);
        return result;
    }

    /** 分页查询在途与历史实例。 */
    public PageResult<Map<String, Object>> instances(int page, int size, String status, String keyword) {
        db.requirePermission("erp:approval:admin:instance");
        int p = Math.max(page, 1);
        int s = Math.min(Math.max(size, 1), 100);
        long tenantId = db.tenantId();
        return instanceRepository.page(tenantId, status, keyword, p, s);
    }

    /** 查询定时作业、死信作业与本地事件发件箱。 */
    public Map<String, Object> jobs() {
        db.requirePermission("erp:approval:admin:job");
        long tenantId = db.tenantId();
        List<Map<String, Object>> timers = gateway.timerJobs(tenantId);
        List<Map<String, Object>> deadLetters = gateway.deadLetterJobs(tenantId);
        List<Map<String, Object>> events = outboxRepository.recentForJobs(tenantId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("timers", timers);
        result.put("deadLetters", deadLetters);
        result.put("outbox", events);
        return result;
    }

    /** 查询当前租户的 Flowable 死信作业。 */
    public List<Map<String, Object>> deadLetters() {
        db.requirePermission("erp:approval:admin:job");
        return gateway.deadLetterJobs(db.tenantId());
    }

    /** 重试指定类型的 Flowable 作业。 */
    public Map<String, Object> retryJob(String type, String jobId) {
        db.requirePermission("erp:approval:admin:job");
        if (jobId == null || jobId.isBlank()) {
            throw BizException.badRequest("approval.error.job_id_required");
        }
        String normalized = type == null ? "" : type.trim().toUpperCase();
        long tenantId = db.tenantId();
        boolean retried;
        if ("DEADLETTER".equals(normalized) || "DEAD".equals(normalized)) {
            retried = gateway.retryDeadLetterJob(tenantId, jobId);
        } else if ("TIMER".equals(normalized)) {
            retried = gateway.retryTimerJob(tenantId, jobId);
        } else {
            throw BizException.badRequest("approval.error.job_type_invalid");
        }
        if (!retried) {
            throw BizException.notFound("approval.error.job_not_found");
        }
        writeAdminLog(tenantId, "RETRY_JOB", "JOB", jobId, Map.of("type", normalized), null);
        return Map.of("jobId", jobId, "type", normalized, "retried", true);
    }

    /** 重试一条本地事件投递。 */
    public Map<String, Object> retryOutbox(long id) {
        db.requirePermission("erp:approval:admin:job");
        Map<String, Object> result = outbox.retry(id);
        writeAdminLog(db.tenantId(), "RETRY_OUTBOX", "OUTBOX", String.valueOf(id), result, null);
        return result;
    }

    /** 分页查询管理操作审计日志。 */
    public PageResult<Map<String, Object>> auditLogs(int page, int size, String action) {
        db.requirePermission("erp:approval:admin:audit");
        int p = Math.max(page, 1);
        int s = Math.min(Math.max(size, 1), 100);
        long tenantId = db.tenantId();
        return auditRepository.page(tenantId, action, p, s);
    }

    /** 读取当前租户审批配置，未配置时返回默认值。 */
    public Map<String, Object> tenantConfig() {
        db.requirePermission("erp:approval:admin:tenant-config");
        long tenantId = db.tenantId();
        TenantConfigPo config = tenantConfigRepository.findByTenant(tenantId);
        if (config != null) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("tenant_id", config.tenantId);
            item.put("timezone", config.timezone);
            item.put("notification_channels_json", config.notificationChannelsJson);
            item.put("reject_default", config.rejectDefault);
            item.put("retention_days", config.retentionDays);
            item.put("schema_mode", config.schemaMode);
            item.put("updated_at", config.updatedAt);
            return item;
        }
        Map<String, Object> defaults = new LinkedHashMap<>();
        defaults.put("tenantId", tenantId);
        defaults.put("timezone", "Asia/Shanghai");
        defaults.put("notificationChannelsJson", "[\"IN_APP\"]");
        defaults.put("rejectDefault", true);
        defaults.put("retentionDays", 365);
        defaults.put("schemaMode", "SHARED");
        return defaults;
    }

    /** 新增或更新当前租户审批配置。 */
    public Map<String, Object> updateTenantConfig(Map<String, Object> body) {
        db.requirePermission("erp:approval:admin:tenant-config");
        long tenantId = db.tenantId();
        TenantConfigPo existing = tenantConfigRepository.findByTenant(tenantId);
        String currentTimezone = existing != null && existing.timezone != null ? existing.timezone : "Asia/Shanghai";
        String currentChannels = existing != null && existing.notificationChannelsJson != null
                ? existing.notificationChannelsJson : "[\"IN_APP\"]";
        boolean currentRejectDefault = existing == null || existing.rejectDefault == null || existing.rejectDefault != 0;
        int currentRetentionDays = existing != null && existing.retentionDays != null ? existing.retentionDays : 365;
        String currentSchemaMode = existing != null && existing.schemaMode != null ? existing.schemaMode : "SHARED";
        String timezone = text(body.get("timezone"), currentTimezone, 64);
        String channels = text(body.get("notificationChannelsJson"), currentChannels, 1024);
        boolean rejectDefault = body.containsKey("rejectDefault")
                ? Boolean.parseBoolean(String.valueOf(body.get("rejectDefault")))
                : currentRejectDefault;
        int retentionDays = intValue(body.get("retentionDays"), currentRetentionDays);
        String schemaMode = text(body.get("schemaMode"), currentSchemaMode, 32);
        TenantConfigPo config = new TenantConfigPo();
        config.tenantId = tenantId;
        config.timezone = timezone;
        config.notificationChannelsJson = channels;
        config.rejectDefault = rejectDefault ? 1 : 0;
        config.retentionDays = retentionDays;
        config.schemaMode = schemaMode;
        config.updatedAt = LocalDateTime.now();
        if (existing != null) {
            tenantConfigRepository.update(config);
        } else {
            tenantConfigRepository.insert(config);
        }
        writeAdminLog(tenantId, "UPDATE_TENANT_CONFIG", "TENANT_CONFIG", String.valueOf(tenantId), body, null);
        return tenantConfig();
    }

    /** 查询已注册的远程服务。 */
    public List<Map<String, Object>> remoteServices() {
        db.requirePermission("erp:approval:admin:tenant-config");
        return remoteServiceRepository.list(db.tenantId());
    }

    /** 新增或更新远程服务注册信息。 */
    public Map<String, Object> saveRemoteService(Map<String, Object> body) {
        db.requirePermission("erp:approval:admin:tenant-config");
        long tenantId = db.tenantId();
        Object idValue = body.get("id");
        String serviceKey = requiredText(body.get("serviceKey"), "serviceKey", 128);
        String name = requiredText(body.get("name"), "name", 256);
        String baseUrl = requiredText(body.get("baseUrl"), "baseUrl", 512);
        String authType = body.get("authType") == null ? null : String.valueOf(body.get("authType"));
        String secretRef = body.get("secretRef") == null ? null : String.valueOf(body.get("secretRef"));
        int timeoutMs = Math.min(Math.max(intValue(body.get("timeoutMs"), 3000), 100), 60000);
        boolean enabled = body.get("enabled") == null || Boolean.parseBoolean(String.valueOf(body.get("enabled")));
        LocalDateTime now = LocalDateTime.now();
        long id;
        if (idValue != null) {
            id = ((Number) idValue).longValue();
            RemoteServicePo service = new RemoteServicePo();
            service.id = id;
            service.tenantId = tenantId;
            service.serviceKey = serviceKey;
            service.name = name;
            service.baseUrl = baseUrl;
            service.authType = authType;
            service.secretRef = secretRef;
            service.timeoutMs = timeoutMs;
            service.enabled = enabled ? 1 : 0;
            service.updatedBy = db.numericUserId();
            service.updatedAt = now;
            int rows = remoteServiceRepository.update(service);
            if (rows == 0) {
                throw BizException.notFound("approval.error.remote_service_not_found");
            }
        } else {
            id = ApprovalIds.next();
            RemoteServicePo service = new RemoteServicePo();
            service.id = id;
            service.tenantId = tenantId;
            service.serviceKey = serviceKey;
            service.name = name;
            service.baseUrl = baseUrl;
            service.authType = authType;
            service.secretRef = secretRef;
            service.timeoutMs = timeoutMs;
            service.enabled = enabled ? 1 : 0;
            service.createdBy = db.numericUserId();
            service.createdAt = now;
            service.updatedBy = db.numericUserId();
            service.updatedAt = now;
            remoteServiceRepository.insert(service);
        }
        writeAdminLog(tenantId, "SAVE_REMOTE_SERVICE", "REMOTE_SERVICE", String.valueOf(id), body, null);
        return Map.of("id", id, "serviceKey", serviceKey, "enabled", enabled);
    }

    /** 删除远程服务注册信息。 */
    public Map<String, Object> deleteRemoteService(long id) {
        db.requirePermission("erp:approval:admin:tenant-config");
        long tenantId = db.tenantId();
        int deleted = remoteServiceRepository.delete(tenantId, id);
        if (deleted == 0) {
            throw BizException.notFound("approval.error.remote_service_not_found");
        }
        writeAdminLog(tenantId, "DELETE_REMOTE_SERVICE", "REMOTE_SERVICE", String.valueOf(id),
                Map.of("id", id), null);
        return Map.of("id", id, "deleted", true);
    }

    /** 健康检查：数据库、引擎表与关键积压指标。 */
    public Map<String, Object> health() {
        db.requirePermission("erp:approval:task:read");
        long tenantId = db.tenantId();
        long activeInstances = instanceRepository.countActive(tenantId);
        long pendingOutbox = outboxRepository.countPending(tenantId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "UP");
        result.put("database", "UP");
        result.put("engine", "UP");
        result.put("activeInstances", activeInstances);
        result.put("pendingOutbox", pendingOutbox);
        result.put("timerJobs", gateway.timerJobs(tenantId).size());
        result.put("deadLetterJobs", gateway.deadLetterJobs(tenantId).size());
        result.put("checkedAt", LocalDateTime.now());
        return result;
    }

    private DefinitionPo requireDefinition(long id) {
        DefinitionPo row = definitionRepository.findDefinition(db.tenantId(), id);
        if (row == null) {
            throw BizException.notFound("approval.error.definition_not_found");
        }
        return row;
    }

    private void writeAdminLog(long tenantId, String action, String targetType, String targetId,
                               Object detail, String reason) {
        AdminLogPo log = new AdminLogPo();
        log.id = ApprovalIds.next();
        log.tenantId = tenantId;
        log.operatorId = db.userId();
        log.action = action;
        log.targetType = targetType;
        log.targetId = targetId;
        log.detailJson = detail == null ? null : JsonUtils.toJson(detail);
        log.reason = reason;
        log.createdAt = LocalDateTime.now();
        auditRepository.insertLog(log);
    }

    private static String text(Object value, String fallback, int max) {
        String result = value == null || String.valueOf(value).isBlank() ? fallback : String.valueOf(value).trim();
        return result.length() > max ? result.substring(0, max) : result;
    }

    private static String requiredText(Object value, String field, int max) {
        if (value == null || String.valueOf(value).isBlank()) {
            throw BizException.badRequest("approval.error.field_required");
        }
        String result = String.valueOf(value).trim();
        return result.length() > max ? result.substring(0, max) : result;
    }

    private static int intValue(Object value, int fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return value instanceof Number number ? number.intValue() : Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
