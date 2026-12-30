package com.snail.erp.approval.application;

import com.snail.erp.approval.infrastructure.persistence.repository.ApprovalTemplateRepository;
import com.snail.platform.framework.core.error.BizException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** 审批流程模板：系统模板全局共享，租户模板按租户隔离。 */
@Service
public class ApprovalTemplateService {

    private final ApprovalJdbc store;
    private final ApprovalBpmnValidator validator;
    private final ApprovalTemplateRepository repository;

    public ApprovalTemplateService(ApprovalJdbc store, ApprovalBpmnValidator validator,
                                   ApprovalTemplateRepository repository) {
        this.store = store;
        this.validator = validator;
        this.repository = repository;
    }

    /** 模板列表。 */
    public List<Map<String, Object>> list(String category, String keyword) {
        store.requirePermission("erp:approval:template:list");
        long tenantId = store.tenantId();
        return repository.list(tenantId, category, keyword);
    }

    /** 模板详情（含 BPMN 与表单）。 */
    public Map<String, Object> detail(long id) {
        store.requirePermission("erp:approval:template:list");
        long tenantId = store.tenantId();
        Map<String, Object> row = repository.detail(tenantId, id);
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
        if (repository.existsByKey(tenantId, templateKey)) {
            throw BizException.conflict("approval.error.template_exists");
        }
        long id = ApprovalIds.next();
        LocalDateTime now = LocalDateTime.now();
        Long operatorId = store.numericUserId();
        repository.insert(id, tenantId, templateKey, name, text(input.get("category")), text(input.get("description")),
                xml, text(input.get("formSchemaJson")), operatorId, now);
        return detail(id);
    }

    /** 删除租户模板（系统模板不可删）。 */
    public void delete(long id) {
        store.requirePermission("erp:approval:template:delete");
        long tenantId = store.tenantId();
        int updated = repository.softDelete(id, tenantId, store.numericUserId(), LocalDateTime.now());
        if (updated == 0) {
            throw BizException.notFound("approval.error.template_not_found");
        }
    }

    private static String text(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value);
    }
}
