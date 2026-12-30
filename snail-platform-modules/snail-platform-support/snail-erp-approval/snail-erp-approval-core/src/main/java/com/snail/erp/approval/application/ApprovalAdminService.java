package com.snail.erp.approval.application;

import com.snail.erp.approval.infrastructure.flowable.ApprovalEngineGateway;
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

    public ApprovalAdminService(ApprovalJdbc db, ApprovalEngineGateway gateway, ApprovalOutboxService outbox) {
        this.db = db;
        this.gateway = gateway;
        this.outbox = outbox;
    }

    /** 分页查询流程定义。 */
    public PageResult<Map<String, Object>> definitions(int page, int size, String keyword, String status) {
        db.requirePermission("erp:approval:admin:definition");
        int p = Math.max(page, 1);
        int s = Math.min(Math.max(size, 1), 100);
        long tenantId = db.tenantId();
        StringBuilder where = new StringBuilder(" WHERE d.tenant_id = ?");
        java.util.List<Object> args = new java.util.ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (d.model_key LIKE ? OR m.name LIKE ?)");
            String like = "%" + keyword.trim() + "%";
            args.add(like);
            args.add(like);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND d.status = ?");
            args.add(status);
        }
        Long total = db.jdbc().queryForObject(
                "SELECT COUNT(*) FROM erp_approval_definition d LEFT JOIN erp_approval_model m"
                        + " ON m.id = d.model_id AND m.tenant_id = d.tenant_id" + where,
                Long.class, args.toArray());
        args.add(s);
        args.add((long) (p - 1) * s);
        List<Map<String, Object>> items = db.jdbc().query(
                "SELECT d.id, d.model_id, d.model_key, m.name, d.process_definition_id, d.version_no, d.status,"
                        + " d.published_by, d.published_at, d.created_at FROM erp_approval_definition d"
                        + " LEFT JOIN erp_approval_model m ON m.id = d.model_id AND m.tenant_id = d.tenant_id"
                        + where + " ORDER BY d.created_at DESC LIMIT ? OFFSET ?",
                (rs, n) -> ApprovalRows.map(rs, n), args.toArray());
        return PageResult.of(items, total == null ? 0 : total, p, s);
    }

    /** 查询流程定义 BPMN XML。 */
    public Map<String, Object> definitionXml(long id) {
        db.requirePermission("erp:approval:admin:definition");
        Map<String, Object> row = requireDefinition(id);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", id);
        result.put("modelKey", row.get("modelKey"));
        result.put("versionNo", row.get("versionNo"));
        result.put("status", row.get("status"));
        result.put("bpmnXml", row.get("bpmnXml"));
        return result;
    }

    /** 挂起或激活流程定义及其在途实例。 */
    public Map<String, Object> setDefinitionStatus(long id, boolean active) {
        db.requirePermission("erp:approval:admin:definition");
        long tenantId = db.tenantId();
        Map<String, Object> row = requireDefinition(id);
        String processDefinitionId = (String) row.get("processDefinitionId");
        if (processDefinitionId == null || processDefinitionId.isBlank()) {
            throw BizException.conflict("approval.error.definition_not_deployed");
        }
        if (active) {
            gateway.activateProcessDefinition(processDefinitionId);
        } else {
            gateway.suspendProcessDefinition(processDefinitionId);
        }
        String status = active ? "ACTIVE" : "SUSPENDED";
        db.jdbc().update("UPDATE erp_approval_definition SET status = ? WHERE id = ? AND tenant_id = ?",
                status, id, tenantId);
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
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        java.util.List<Object> args = new java.util.ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status);
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (business_title LIKE ? OR business_key LIKE ? OR business_type LIKE ?)");
            String like = "%" + keyword.trim() + "%";
            args.add(like);
            args.add(like);
            args.add(like);
        }
        Long total = db.jdbc().queryForObject("SELECT COUNT(*) FROM erp_approval_instance" + where,
                Long.class, args.toArray());
        args.add(s);
        args.add((long) (p - 1) * s);
        List<Map<String, Object>> items = db.jdbc().query(
                "SELECT id, business_type, business_key, business_title, model_key, definition_id,"
                        + " definition_version, process_instance_id, start_user_id, start_user_name, status,"
                        + " status_reason, start_time, end_time, finish_action FROM erp_approval_instance"
                        + where + " ORDER BY start_time DESC LIMIT ? OFFSET ?",
                (rs, n) -> ApprovalRows.map(rs, n), args.toArray());
        return PageResult.of(items, total == null ? 0 : total, p, s);
    }

    /** 查询定时作业、死信作业与本地事件发件箱。 */
    public Map<String, Object> jobs() {
        db.requirePermission("erp:approval:admin:job");
        long tenantId = db.tenantId();
        List<Map<String, Object>> timers = gateway.timerJobs(tenantId);
        List<Map<String, Object>> deadLetters = gateway.deadLetterJobs(tenantId);
        List<Map<String, Object>> events = db.jdbc().query(
                "SELECT id, event_id, event_type, aggregate_type, aggregate_id, status, retry_count, next_retry_at,"
                        + " last_error, created_at, sent_at FROM erp_approval_outbox_event"
                        + " WHERE tenant_id = ? ORDER BY created_at DESC LIMIT 100",
                (rs, n) -> ApprovalRows.map(rs, n), db.tenantId());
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
        String where = " WHERE tenant_id = ?" + (action != null && !action.isBlank() ? " AND action = ?" : "");
        Object[] countArgs = action == null || action.isBlank() ? new Object[]{tenantId} : new Object[]{tenantId, action};
        Long total = db.jdbc().queryForObject("SELECT COUNT(*) FROM erp_approval_admin_log" + where, Long.class, countArgs);
        Object[] listArgs = action == null || action.isBlank()
                ? new Object[]{tenantId, s, (long) (p - 1) * s}
                : new Object[]{tenantId, action, s, (long) (p - 1) * s};
        List<Map<String, Object>> items = db.jdbc().query(
                "SELECT id, operator_id, action, target_type, target_id, detail_json, reason, created_at"
                        + " FROM erp_approval_admin_log" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                (rs, n) -> ApprovalRows.map(rs, n), listArgs);
        return PageResult.of(items, total == null ? 0 : total, p, s);
    }

    /** 读取当前租户审批配置，未配置时返回默认值。 */
    public Map<String, Object> tenantConfig() {
        db.requirePermission("erp:approval:admin:tenant-config");
        List<Map<String, Object>> rows = db.jdbc().query(
                "SELECT * FROM erp_approval_tenant_config WHERE tenant_id = ?",
                (rs, n) -> ApprovalRows.map(rs, n), db.tenantId());
        if (!rows.isEmpty()) {
            return rows.get(0);
        }
        Map<String, Object> defaults = new LinkedHashMap<>();
        defaults.put("tenantId", db.tenantId());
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
        Map<String, Object> current = tenantConfig();
        String timezone = text(body.get("timezone"), (String) current.get("timezone"), 64);
        String channels = text(body.get("notificationChannelsJson"), (String) current.get("notificationChannelsJson"), 1024);
        boolean rejectDefault = body.containsKey("rejectDefault")
                ? Boolean.parseBoolean(String.valueOf(body.get("rejectDefault")))
                : Boolean.TRUE.equals(current.get("rejectDefault"));
        int retentionDays = intValue(body.get("retentionDays"), current.get("retentionDays") == null
                ? 365 : ((Number) current.get("retentionDays")).intValue());
        String schemaMode = text(body.get("schemaMode"), (String) current.get("schemaMode"), 32);
        boolean exists = current.containsKey("updatedAt");
        if (exists) {
            db.jdbc().update(
                    "UPDATE erp_approval_tenant_config SET timezone = ?, notification_channels_json = ?,"
                            + " reject_default = ?, retention_days = ?, schema_mode = ?, updated_at = ? WHERE tenant_id = ?",
                    timezone, channels, rejectDefault ? 1 : 0, retentionDays, schemaMode, LocalDateTime.now(), tenantId);
        } else {
            db.jdbc().update(
                    "INSERT INTO erp_approval_tenant_config (tenant_id, timezone, notification_channels_json,"
                            + " reject_default, retention_days, schema_mode, updated_at) VALUES (?,?,?,?,?,?,?)",
                    tenantId, timezone, channels, rejectDefault ? 1 : 0, retentionDays, schemaMode, LocalDateTime.now());
        }
        writeAdminLog(tenantId, "UPDATE_TENANT_CONFIG", "TENANT_CONFIG", String.valueOf(tenantId), body, null);
        return tenantConfig();
    }

    /** 查询已注册的远程服务。 */
    public List<Map<String, Object>> remoteServices() {
        db.requirePermission("erp:approval:admin:tenant-config");
        return db.jdbc().query(
                "SELECT id, service_key, name, base_url, auth_type, secret_ref, timeout_ms, enabled, created_at, updated_at"
                        + " FROM erp_approval_remote_service WHERE tenant_id = ? ORDER BY id",
                (rs, n) -> ApprovalRows.map(rs, n), db.tenantId());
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
            int rows = db.jdbc().update(
                    "UPDATE erp_approval_remote_service SET service_key = ?, name = ?, base_url = ?, auth_type = ?,"
                            + " secret_ref = ?, timeout_ms = ?, enabled = ?, updated_by = ?, updated_at = ?"
                            + " WHERE id = ? AND tenant_id = ?",
                    serviceKey, name, baseUrl, authType, secretRef, timeoutMs, enabled ? 1 : 0,
                    db.numericUserId(), now, id, tenantId);
            if (rows == 0) {
                throw BizException.notFound("approval.error.remote_service_not_found");
            }
        } else {
            id = ApprovalIds.next();
            db.jdbc().update(
                    "INSERT INTO erp_approval_remote_service (id, tenant_id, service_key, name, base_url, auth_type,"
                            + " secret_ref, timeout_ms, enabled, created_by, created_at, updated_by, updated_at)"
                            + " VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    id, tenantId, serviceKey, name, baseUrl, authType, secretRef, timeoutMs, enabled ? 1 : 0,
                    db.numericUserId(), now, db.numericUserId(), now);
        }
        writeAdminLog(tenantId, "SAVE_REMOTE_SERVICE", "REMOTE_SERVICE", String.valueOf(id), body, null);
        return Map.of("id", id, "serviceKey", serviceKey, "enabled", enabled);
    }

    /** 删除远程服务注册信息。 */
    public Map<String, Object> deleteRemoteService(long id) {
        db.requirePermission("erp:approval:admin:tenant-config");
        long tenantId = db.tenantId();
        int deleted = db.jdbc().update(
                "DELETE FROM erp_approval_remote_service WHERE id = ? AND tenant_id = ?", id, tenantId);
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
        Long activeInstances = db.jdbc().queryForObject(
                "SELECT COUNT(*) FROM erp_approval_instance WHERE tenant_id = ? AND status IN ('RUNNING','SUSPENDED')",
                Long.class, tenantId);
        Long pendingOutbox = db.jdbc().queryForObject(
                "SELECT COUNT(*) FROM erp_approval_outbox_event WHERE tenant_id = ? AND status IN ('NEW','FAILED')",
                Long.class, tenantId);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "UP");
        result.put("database", "UP");
        result.put("engine", "UP");
        result.put("activeInstances", activeInstances == null ? 0 : activeInstances);
        result.put("pendingOutbox", pendingOutbox == null ? 0 : pendingOutbox);
        result.put("timerJobs", gateway.timerJobs(tenantId).size());
        result.put("deadLetterJobs", gateway.deadLetterJobs(tenantId).size());
        result.put("checkedAt", LocalDateTime.now());
        return result;
    }

    private Map<String, Object> requireDefinition(long id) {
        List<Map<String, Object>> rows = db.jdbc().query(
                "SELECT * FROM erp_approval_definition WHERE id = ? AND tenant_id = ?",
                (rs, n) -> ApprovalRows.map(rs, n), id, db.tenantId());
        if (rows.isEmpty()) {
            throw BizException.notFound("approval.error.definition_not_found");
        }
        return rows.get(0);
    }

    private void writeAdminLog(long tenantId, String action, String targetType, String targetId,
                               Object detail, String reason) {
        db.jdbc().update(
                "INSERT INTO erp_approval_admin_log (id, tenant_id, operator_id, action, target_type, target_id,"
                        + " detail_json, reason, created_at) VALUES (?,?,?,?,?,?,?,?,?)",
                ApprovalIds.next(), tenantId, db.userId(), action, targetType, targetId,
                detail == null ? null : JsonUtils.toJson(detail), reason, LocalDateTime.now());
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
