package com.snail.erp.approval.infrastructure.persistence.repository;

import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalSmallTemplateMapper;
import com.snail.erp.approval.infrastructure.persistence.po.TemplatePo;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;

/** 审批模板仓储：对上层返回与原查询一致的 Map 结构。 */
@Repository
public class ApprovalTemplateRepository {

    private final ApprovalSmallTemplateMapper mapper;

    public ApprovalTemplateRepository(ApprovalPersistence persistence) {
        this.mapper = persistence.mapper(ApprovalSmallTemplateMapper.class);
    }

    /** 查询租户可见的启用模板列表。 */
    public List<Map<String, Object>> list(long tenantId, String category, String keyword) {
        String categoryParam = category == null || category.isBlank() ? null : category;
        String keywordPattern = keyword == null || keyword.isBlank() ? null : "%" + keyword + "%";
        List<TemplatePo> rows = mapper.selectActive(tenantId, categoryParam, keywordPattern);
        List<Map<String, Object>> result = new ArrayList<>(rows.size());
        for (TemplatePo po : rows) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", po.id);
            row.put("tenantId", po.tenantId);
            row.put("templateKey", po.templateKey);
            row.put("name", po.name);
            row.put("category", po.category);
            row.put("description", po.description);
            row.put("status", po.status);
            row.put("versionNo", po.versionNo);
            row.put("createdAt", po.createdAt);
            result.add(row);
        }
        return result;
    }

    /** 查询租户可读的模板详情，不存在时返回 null。 */
    public Map<String, Object> detail(long tenantId, long id) {
        TemplatePo po = mapper.selectDetail(id, tenantId);
        if (po == null) {
            return null;
        }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", po.id);
        row.put("tenantId", po.tenantId);
        row.put("templateKey", po.templateKey);
        row.put("name", po.name);
        row.put("category", po.category);
        row.put("description", po.description);
        row.put("bpmnXml", po.bpmnXml);
        row.put("formSchemaJson", po.formSchemaJson);
        row.put("status", po.status);
        row.put("versionNo", po.versionNo);
        return row;
    }

    /** 判断租户内模板键是否已存在。 */
    public boolean existsByKey(long tenantId, String templateKey) {
        Long count = mapper.countByKey(tenantId, templateKey);
        return count != null && count > 0;
    }

    /** 新建租户模板。 */
    public void insert(long id, long tenantId, String templateKey, String name, String category, String description,
                       String bpmnXml, String formSchemaJson, Long operatorId, LocalDateTime now) {
        TemplatePo po = new TemplatePo();
        po.id = id;
        po.tenantId = tenantId;
        po.templateKey = templateKey;
        po.name = name;
        po.category = category;
        po.description = description;
        po.bpmnXml = bpmnXml;
        po.formSchemaJson = formSchemaJson;
        po.createdBy = operatorId;
        po.createdAt = now;
        po.updatedBy = operatorId;
        po.updatedAt = now;
        mapper.insertTemplate(po);
    }

    /** 新建 tenant_id=0 的系统模板。 */
    public void insertSystem(long id, String templateKey, String name, String category, String description,
                             String bpmnXml, LocalDateTime now) {
        TemplatePo po = new TemplatePo();
        po.id = id;
        po.templateKey = templateKey;
        po.name = name;
        po.category = category;
        po.description = description;
        po.bpmnXml = bpmnXml;
        po.createdAt = now;
        po.updatedAt = now;
        mapper.insertSystemTemplate(po);
    }

    /** 软删除租户模板，返回受影响行数。 */
    public int softDelete(long id, long tenantId, Long operatorId, LocalDateTime now) {
        return mapper.softDelete(id, tenantId, operatorId, now);
    }
}
