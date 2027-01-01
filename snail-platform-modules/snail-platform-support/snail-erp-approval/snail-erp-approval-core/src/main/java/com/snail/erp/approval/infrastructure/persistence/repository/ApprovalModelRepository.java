package com.snail.erp.approval.infrastructure.persistence.repository;

import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalDefinitionMapper;
import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalModelAdminLogMapper;
import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalModelMapper;
import com.snail.erp.approval.infrastructure.persistence.po.AdminLogPo;
import com.snail.erp.approval.infrastructure.persistence.po.DefinitionPo;
import com.snail.erp.approval.infrastructure.persistence.po.ModelPo;
import com.snail.erp.approval.infrastructure.persistence.po.TemplatePo;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** 审批模型、发布定义与管理日志的数据访问入口。 */
@Component
public class ApprovalModelRepository {

    private final ApprovalModelMapper modelMapper;
    private final ApprovalDefinitionMapper definitionMapper;
    private final ApprovalModelAdminLogMapper adminLogMapper;

    public ApprovalModelRepository(ApprovalPersistence persistence) {
        this.modelMapper = persistence.mapper(ApprovalModelMapper.class);
        this.definitionMapper = persistence.mapper(ApprovalDefinitionMapper.class);
        this.adminLogMapper = persistence.mapper(ApprovalModelAdminLogMapper.class);
    }

    /** 统计符合条件的模型总数。 */
    public Long countModels(long tenantId, String keyword, String status) {
        return modelMapper.countModels(tenantId, keywordPattern(keyword), normalize(status));
    }

    /** 分页查询模型摘要，返回列与旧接口 Map 键一致。 */
    public List<Map<String, Object>> listModels(long tenantId, String keyword, String status, int limit, long offset) {
        List<ModelPo> rows = modelMapper.selectModelPage(tenantId, keywordPattern(keyword), normalize(status),
                limit, offset);
        List<Map<String, Object>> items = new ArrayList<>(rows.size());
        for (ModelPo row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.id);
            item.put("tenantId", row.tenantId);
            item.put("modelKey", row.modelKey);
            item.put("name", row.name);
            item.put("category", row.category);
            item.put("description", row.description);
            item.put("status", row.status);
            item.put("currentDefinitionId", row.currentDefinitionId);
            item.put("versionLock", row.versionLock);
            item.put("createdBy", row.createdBy);
            item.put("createdAt", row.createdAt);
            item.put("updatedBy", row.updatedBy);
            item.put("updatedAt", row.updatedAt);
            items.add(item);
        }
        return items;
    }

    /** 查询模型详情（含草稿），不存在返回 null。 */
    public Map<String, Object> findModelDetail(long tenantId, long id) {
        ModelPo row = modelMapper.selectModelDetail(id, tenantId);
        if (row == null) {
            return null;
        }
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", row.id);
        item.put("tenantId", row.tenantId);
        item.put("modelKey", row.modelKey);
        item.put("name", row.name);
        item.put("category", row.category);
        item.put("description", row.description);
        item.put("status", row.status);
        item.put("currentDefinitionId", row.currentDefinitionId);
        item.put("draftBpmnXml", row.draftBpmnXml);
        item.put("draftFormSchemaJson", row.draftFormSchemaJson);
        item.put("formSchemaJson", row.formSchemaJson);
        item.put("versionLock", row.versionLock);
        item.put("createdBy", row.createdBy);
        item.put("createdAt", row.createdAt);
        item.put("updatedBy", row.updatedBy);
        item.put("updatedAt", row.updatedAt);
        return item;
    }

    /** 按模板键查询全局或当前租户的启用模板。 */
    public Map<String, Object> findActiveTemplate(long tenantId, String templateKey) {
        TemplatePo row = modelMapper.selectActiveTemplate(tenantId, templateKey);
        if (row == null) {
            return null;
        }
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("bpmnXml", row.bpmnXml);
        item.put("formSchemaJson", row.formSchemaJson);
        item.put("category", row.category);
        return item;
    }

    /** 统计同租户下模型键数量（含已删除记录）。 */
    public Long countByModelKey(long tenantId, String modelKey) {
        return modelMapper.countByModelKey(tenantId, modelKey);
    }

    /** 新增模型草稿。 */
    public void insertModel(long id, long tenantId, String modelKey, String name, String category,
                            String description, String draftBpmnXml, String draftFormSchemaJson,
                            Long operatorId, LocalDateTime now) {
        ModelPo model = new ModelPo();
        model.id = id;
        model.tenantId = tenantId;
        model.modelKey = modelKey;
        model.name = name;
        model.category = category;
        model.description = description;
        model.status = "DRAFT";
        model.draftBpmnXml = draftBpmnXml;
        model.draftFormSchemaJson = draftFormSchemaJson;
        model.versionLock = 0;
        model.createdBy = operatorId;
        model.createdAt = now;
        model.updatedBy = operatorId;
        model.updatedAt = now;
        model.deleted = 0;
        modelMapper.insertModel(model);
    }

    /** 按 version_lock 乐观锁更新模型草稿，返回影响行数。 */
    public int updateDraft(long id, long tenantId, String name, String category, String description,
                           String draftBpmnXml, String draftFormSchemaJson, Long updatedBy,
                           LocalDateTime updatedAt, long expectedVersion) {
        return modelMapper.updateDraft(id, tenantId, name, category, description, draftBpmnXml,
                draftFormSchemaJson, updatedBy, updatedAt, expectedVersion);
    }

    /** 发布后回写模型当前定义、状态与草稿内容。 */
    public int updatePublished(long id, long tenantId, long definitionId, String draftBpmnXml,
                               String formSchemaJson, Long updatedBy, LocalDateTime updatedAt) {
        return modelMapper.updatePublished(id, tenantId, definitionId, draftBpmnXml, formSchemaJson,
                updatedBy, updatedAt);
    }

    /** 启用或停用已发布过的模型。 */
    public int updateStatus(long id, long tenantId, String status, Long updatedBy, LocalDateTime updatedAt) {
        return modelMapper.updateStatus(id, tenantId, status, updatedBy, updatedAt);
    }

    /** 随模型启停同步已发布定义状态。 */
    public int updateDefinitionStatusByModel(long tenantId, long modelId, String fromStatus, String toStatus) {
        return definitionMapper.updateStatusByModel(tenantId, modelId, fromStatus, toStatus);
    }

    /** 逻辑删除模型。 */
    public int softDelete(long id, long tenantId, Long updatedBy, LocalDateTime updatedAt) {
        return modelMapper.softDelete(id, tenantId, updatedBy, updatedAt);
    }

    /** 查询模型已发布的最大版本号，无版本时返回 0。 */
    public Integer selectMaxDefinitionVersion(long tenantId, long modelId) {
        return definitionMapper.selectMaxVersion(tenantId, modelId);
    }

    /** 新增不可变发布定义。 */
    public void insertDefinition(long id, long tenantId, long modelId, String modelKey,
                                 String processDefinitionId, String flowableDeploymentId, int versionNo,
                                 String bpmnXml, String formSchemaJson, String xmlChecksum,
                                 Long publishedBy, LocalDateTime now) {
        DefinitionPo definition = new DefinitionPo();
        definition.id = id;
        definition.tenantId = tenantId;
        definition.modelId = modelId;
        definition.modelKey = modelKey;
        definition.processDefinitionId = processDefinitionId;
        definition.flowableDeploymentId = flowableDeploymentId;
        definition.versionNo = versionNo;
        definition.status = "ACTIVE";
        definition.bpmnXml = bpmnXml;
        definition.formSchemaJson = formSchemaJson;
        definition.xmlChecksum = xmlChecksum;
        definition.publishedBy = publishedBy;
        definition.publishedAt = now;
        definition.createdAt = now;
        definitionMapper.insertDefinition(definition);
    }

    /** 查询模型已发布版本列表，按版本号倒序。 */
    public List<Map<String, Object>> listVersions(long tenantId, long modelId) {
        List<DefinitionPo> rows = definitionMapper.selectVersions(tenantId, modelId);
        List<Map<String, Object>> items = new ArrayList<>(rows.size());
        for (DefinitionPo row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.id);
            item.put("versionNo", row.versionNo);
            item.put("status", row.status);
            item.put("processDefinitionId", row.processDefinitionId);
            item.put("xmlChecksum", row.xmlChecksum);
            item.put("publishedBy", row.publishedBy);
            item.put("publishedAt", row.publishedAt);
            item.put("createdAt", row.createdAt);
            items.add(item);
        }
        return items;
    }

    /** 写入审批管理日志。 */
    public void insertAdminLog(long id, long tenantId, String operatorId, String action, String targetType,
                               String targetId, String detailJson, String reason, LocalDateTime now) {
        AdminLogPo log = new AdminLogPo();
        log.id = id;
        log.tenantId = tenantId;
        log.operatorId = operatorId;
        log.action = action;
        log.targetType = targetType;
        log.targetId = targetId;
        log.detailJson = detailJson;
        log.reason = reason;
        log.createdAt = now;
        adminLogMapper.insertAdminLog(log);
    }

    private static String keywordPattern(String keyword) {
        return keyword == null || keyword.isBlank() ? null : "%" + keyword + "%";
    }

    private static String normalize(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
