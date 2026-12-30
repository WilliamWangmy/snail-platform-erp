package com.snail.erp.approval.application;

import com.snail.platform.framework.core.error.BizException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 审批流程模板：系统模板全局共享，租户模板按租户隔离。 */
@Service
public class ApprovalTemplateService {

    private final ApprovalJdbc store;
    private final ApprovalBpmnValidator validator;

    public ApprovalTemplateService(ApprovalJdbc store, ApprovalBpmnValidator validator) {
        this.store = store;
        this.validator = validator;
    }

    /** 模板列表。 */
    public List<Map<String, Object>> list(String category, String keyword) {
        store.requirePermission("erp:approval:template:list");
        long tenantId = store.tenantId();
        StringBuilder sql = new StringBuilder(
                "SELECT id, tenant_id AS tenantId, template_key AS templateKey, name, category, description, "
                        + "status, version_no AS versionNo, created_at AS createdAt FROM erp_approval_template "
                        + "WHERE deleted = 0 AND status = 'ACTIVE' AND tenant_id IN (0, ?)");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (category != null && !category.isBlank()) {
            sql.append(" AND category = ?");
            args.add(category);
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (name LIKE ? OR template_key LIKE ?)");
            args.add("%" + keyword + "%");
            args.add("%" + keyword + "%");
        }
        sql.append(" ORDER BY tenant_id DESC, id ASC");
        return store.jdbc().query(sql.toString(), ApprovalRows::map, args.toArray());
    }

    /** 模板详情（含 BPMN 与表单）。 */
    public Map<String, Object> detail(long id) {
        store.requirePermission("erp:approval:template:list");
        long tenantId = store.tenantId();
        Map<String, Object> row = store.jdbc().query(
                "SELECT id, tenant_id AS tenantId, template_key AS templateKey, name, category, description, "
                        + "bpmn_xml AS bpmnXml, form_schema_json AS formSchemaJson, status, version_no AS versionNo "
                        + "FROM erp_approval_template WHERE id = ? AND deleted = 0 AND tenant_id IN (0, ?)",
                ApprovalRows::map, id, tenantId).stream().findFirst().orElse(null);
        if (row == null) {
            throw BizException.notFound("approval.error.template_not_found");
        }
        return row;
    }

    /** 新建租户模板。 */
    public Map<String, Object> create(Map<String, Object> input) {
        store.requirePermission("erp:approval:template:create");
        long tenantId = store.tenantId();
        String templateKey = text(input.get("templateKey"));
        String name = text(input.get("name"));
        String xml = text(input.get("bpmnXml"));
        if (templateKey == null || name == null) {
            throw BizException.badRequest("approval.error.template_required");
        }
        validator.validate(xml);
        Long exists = store.jdbc().queryForObject(
                "SELECT COUNT(*) FROM erp_approval_template WHERE tenant_id = ? AND template_key = ?", Long.class, tenantId, templateKey);
        if (exists != null && exists > 0) {
            throw BizException.conflict("approval.error.template_exists");
        }
        long id = ApprovalIds.next();
        LocalDateTime now = LocalDateTime.now();
        store.jdbc().update(
                "INSERT INTO erp_approval_template (id, tenant_id, template_key, name, category, description, bpmn_xml, "
                        + "form_schema_json, status, version_no, created_by, created_at, updated_by, updated_at, deleted) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', 1, ?, ?, ?, ?, 0)",
                id, tenantId, templateKey, name, text(input.get("category")), text(input.get("description")), xml,
                text(input.get("formSchemaJson")), store.numericUserId(), Timestamp.valueOf(now), store.numericUserId(), Timestamp.valueOf(now));
        return detail(id);
    }

    /** 删除租户模板（系统模板不可删）。 */
    public void delete(long id) {
        store.requirePermission("erp:approval:template:delete");
        long tenantId = store.tenantId();
        int updated = store.jdbc().update(
                "UPDATE erp_approval_template SET deleted = 1, updated_by = ?, updated_at = ? "
                        + "WHERE id = ? AND tenant_id = ? AND deleted = 0",
                store.numericUserId(), Timestamp.valueOf(LocalDateTime.now()), id, tenantId);
        if (updated == 0) {
            throw BizException.notFound("approval.error.template_not_found");
        }
    }

    private static String text(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value);
    }
}
