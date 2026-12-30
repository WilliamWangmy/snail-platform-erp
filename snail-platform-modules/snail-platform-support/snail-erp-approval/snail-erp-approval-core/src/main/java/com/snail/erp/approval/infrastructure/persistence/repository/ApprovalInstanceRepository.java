package com.snail.erp.approval.infrastructure.persistence.repository;

import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalInstanceMapper;
import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalInstanceQueryMapper;
import com.snail.erp.approval.infrastructure.persistence.po.AdminLogPo;
import com.snail.erp.approval.infrastructure.persistence.po.CcPo;
import com.snail.erp.approval.infrastructure.persistence.po.DefinitionPo;
import com.snail.erp.approval.infrastructure.persistence.po.InstancePo;
import com.snail.erp.approval.infrastructure.persistence.po.MigrationRecordPo;
import com.snail.erp.approval.infrastructure.persistence.po.ModelPo;
import com.snail.erp.approval.infrastructure.persistence.po.NotificationPo;
import com.snail.erp.approval.infrastructure.persistence.po.TaskRecordPo;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;

/**
 * 审批实例及关联台账仓储：封装实例 Mapper 调用并把持久化对象转换为服务层约定的 Map 结构。
 */
@Repository
public class ApprovalInstanceRepository {

    private final ApprovalPersistence persistence;

    public ApprovalInstanceRepository(ApprovalPersistence persistence) {
        this.persistence = persistence;
    }

    private ApprovalInstanceMapper instanceMapper() {
        return persistence.mapper(ApprovalInstanceMapper.class);
    }

    private ApprovalInstanceQueryMapper queryMapper() {
        return persistence.mapper(ApprovalInstanceQueryMapper.class);
    }

    /** 按租户与幂等键查询实例摘要；不存在返回 null。 */
    public Map<String, Object> findIdempotent(long tenantId, String idempotencyKey) {
        InstancePo row = instanceMapper().selectByIdempotencyKey(tenantId, idempotencyKey);
        return row == null ? null : briefMap(row);
    }

    /** 按租户、业务类型与运行中防重键查询实例摘要；不存在返回 null。 */
    public Map<String, Object> findActiveDuplicate(long tenantId, String businessType, String businessKey) {
        InstancePo row = instanceMapper().selectByActiveKey(tenantId, businessType, businessKey);
        return row == null ? null : briefMap(row);
    }

    /** 按租户与模型键查询未删除的模型；不存在返回 null。 */
    public Map<String, Object> findModel(long tenantId, String modelKey) {
        ModelPo row = instanceMapper().selectModelByKey(tenantId, modelKey);
        if (row == null) {
            return null;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", row.id);
        result.put("modelKey", row.modelKey);
        result.put("name", row.name);
        result.put("status", row.status);
        result.put("currentDefinitionId", row.currentDefinitionId);
        result.put("formSchemaJson", row.formSchemaJson);
        return result;
    }

    /** 按租户与主键查询发布定义；不存在返回 null。 */
    public Map<String, Object> findDefinition(long tenantId, long id) {
        DefinitionPo row = instanceMapper().selectDefinition(tenantId, id);
        if (row == null) {
            return null;
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", row.id);
        result.put("modelId", row.modelId);
        result.put("modelKey", row.modelKey);
        result.put("processDefinitionId", row.processDefinitionId);
        result.put("deploymentId", row.flowableDeploymentId);
        result.put("versionNo", row.versionNo);
        result.put("status", row.status);
        result.put("bpmnXml", row.bpmnXml);
        result.put("formSchemaJson", row.formSchemaJson);
        return result;
    }

    /** 按租户与主键查询实例完整视图；不存在返回 null。 */
    public Map<String, Object> findInstance(long tenantId, long id) {
        InstancePo row = instanceMapper().selectInstance(tenantId, id);
        return row == null ? null : instanceMap(row);
    }

    /** 插入运行中实例。 */
    public void insertRunningInstance(long id, long tenantId, String businessType, String businessKey,
                                      String activeKey, String businessTitle, String modelKey, long definitionId,
                                      int definitionVersion, String startUserId, String startUserName,
                                      LocalDateTime startTime, String variablesSnapshotJson,
                                      String subjectSnapshotJson, String formDataJson, String idempotencyKey,
                                      LocalDateTime createdAt, LocalDateTime updatedAt) {
        InstancePo row = new InstancePo();
        row.id = id;
        row.tenantId = tenantId;
        row.businessType = businessType;
        row.businessKey = businessKey;
        row.activeKey = activeKey;
        row.businessTitle = businessTitle;
        row.modelKey = modelKey;
        row.definitionId = definitionId;
        row.definitionVersion = definitionVersion;
        row.startUserId = startUserId;
        row.startUserName = startUserName;
        row.status = "RUNNING";
        row.startTime = startTime;
        row.variablesSnapshotJson = variablesSnapshotJson;
        row.subjectSnapshotJson = subjectSnapshotJson;
        row.formDataJson = formDataJson;
        row.idempotencyKey = idempotencyKey;
        row.createdAt = createdAt;
        row.updatedAt = updatedAt;
        instanceMapper().insertInstance(row);
    }

    /** 回写引擎流程实例 ID。 */
    public void updateProcessInstanceId(long tenantId, long id, String processInstanceId,
                                        LocalDateTime updatedAt) {
        instanceMapper().updateProcessInstanceId(tenantId, id, processInstanceId, updatedAt);
    }

    /** 统计当前用户发起的实例数量。 */
    public long countStarted(long tenantId, String startUserId, String status) {
        return instanceMapper().countStarted(tenantId, startUserId, status);
    }

    /** 分页查询当前用户发起的实例，按开始时间倒序。 */
    public List<Map<String, Object>> selectStarted(long tenantId, String startUserId, String status,
                                                   int limit, int offset) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (InstancePo row : instanceMapper().selectStarted(tenantId, startUserId, status, limit, offset)) {
            items.add(instanceMap(row));
        }
        return items;
    }

    /** 查询轨迹所需的定义 BPMN；不存在返回 null。 */
    public String findBpmnXml(long tenantId, long definitionId) {
        DefinitionPo row = instanceMapper().selectDefinitionForTrace(tenantId, definitionId);
        return row == null ? null : row.bpmnXml;
    }

    /** 查询详情所需的定义 BPMN 与表单结构；不存在返回空 Map。 */
    public Map<String, Object> findDefinitionForm(long tenantId, long definitionId) {
        DefinitionPo row = instanceMapper().selectDefinitionForDetail(tenantId, definitionId);
        Map<String, Object> result = new LinkedHashMap<>();
        if (row != null) {
            result.put("bpmnXml", row.bpmnXml);
            result.put("formSchemaJson", row.formSchemaJson);
        }
        return result;
    }

    /** 查询实例下指定操作人的动作台账数量。 */
    public long countParticipant(long tenantId, long instanceId, String operatorId) {
        return queryMapper().countParticipant(tenantId, instanceId, operatorId);
    }

    /** 查询实例下指定抄送人的记录数量。 */
    public long countCcUser(long tenantId, long instanceId, String userId) {
        return queryMapper().countCcUser(tenantId, instanceId, userId);
    }

    /** 查询实例动作台账（轨迹用）。 */
    public List<Map<String, Object>> findRecords(long tenantId, long instanceId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (TaskRecordPo row : queryMapper().selectRecords(tenantId, instanceId)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.id);
            item.put("taskId", row.taskId);
            item.put("taskDefKey", row.taskDefKey);
            item.put("taskName", row.taskName);
            item.put("action", row.action);
            item.put("operatorId", row.operatorId);
            item.put("operatorName", row.operatorName);
            item.put("targetUserId", row.targetUserId);
            item.put("targetUserName", row.targetUserName);
            item.put("comment", row.comment);
            item.put("occurrenceTime", row.occurrenceTime);
            item.put("createdAt", row.createdAt);
            rows.add(item);
        }
        return rows;
    }

    /** 写入动作台账（不可修改）。 */
    public void insertTaskRecord(long id, long tenantId, long instanceId, String taskId, String taskDefKey,
                                 String taskName, String action, String operatorId, String operatorName,
                                 String targetUserId, String targetUserName, String comment, String variablesJson,
                                 LocalDateTime occurrenceTime, LocalDateTime createdAt) {
        TaskRecordPo row = new TaskRecordPo();
        row.id = id;
        row.tenantId = tenantId;
        row.instanceId = instanceId;
        row.taskId = taskId;
        row.taskDefKey = taskDefKey;
        row.taskName = taskName;
        row.action = action;
        row.operatorId = operatorId;
        row.operatorName = operatorName;
        row.targetUserId = targetUserId;
        row.targetUserName = targetUserName;
        row.comment = comment;
        row.variablesJson = variablesJson;
        row.occurrenceTime = occurrenceTime;
        row.createdAt = createdAt;
        queryMapper().insertTaskRecord(row);
    }

    /** 查询实例抄送记录（不含 id 的轨迹视图）。 */
    public List<Map<String, Object>> findCcForTrace(long tenantId, long instanceId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (CcPo row : queryMapper().selectCc(tenantId, instanceId)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("userId", row.userId);
            item.put("userName", row.userName);
            item.put("readAt", row.readAt);
            item.put("createdAt", row.createdAt);
            rows.add(item);
        }
        return rows;
    }

    /** 查询实例抄送记录（含 id 的详情视图）。 */
    public List<Map<String, Object>> findCcForDetail(long tenantId, long instanceId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (CcPo row : queryMapper().selectCc(tenantId, instanceId)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.id);
            item.put("userId", row.userId);
            item.put("userName", row.userName);
            item.put("readAt", row.readAt);
            item.put("createdAt", row.createdAt);
            rows.add(item);
        }
        return rows;
    }

    /** 查询实例关联的站内通知。 */
    public List<Map<String, Object>> findNotifications(long tenantId, String refId) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (NotificationPo row : queryMapper().selectInstanceNotifications(tenantId, refId)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.id);
            item.put("channel", row.channel);
            item.put("type", row.type);
            item.put("title", row.title);
            item.put("content", row.content);
            item.put("readAt", row.readAt);
            item.put("status", row.status);
            item.put("createdAt", row.createdAt);
            rows.add(item);
        }
        return rows;
    }

    /** 写入管理动作审计日志。 */
    public void insertAdminLog(long id, long tenantId, String operatorId, String action, String targetType,
                               String targetId, String detailJson, LocalDateTime createdAt) {
        AdminLogPo row = new AdminLogPo();
        row.id = id;
        row.tenantId = tenantId;
        row.operatorId = operatorId;
        row.action = action;
        row.targetType = targetType;
        row.targetId = targetId;
        row.detailJson = detailJson;
        row.createdAt = createdAt;
        queryMapper().insertAdminLog(row);
    }

    /** 写入迁移记录（初始状态 EXECUTING）。 */
    public void insertMigrationRecord(long id, long tenantId, long instanceId, long fromDefinitionId,
                                      long toDefinitionId, int fromVersion, int toVersion, String operatorId,
                                      String reason, String detailJson, LocalDateTime createdAt) {
        MigrationRecordPo row = new MigrationRecordPo();
        row.id = id;
        row.tenantId = tenantId;
        row.instanceId = instanceId;
        row.fromDefinitionId = fromDefinitionId;
        row.toDefinitionId = toDefinitionId;
        row.fromVersion = fromVersion;
        row.toVersion = toVersion;
        row.operatorId = operatorId;
        row.reason = reason;
        row.status = "EXECUTING";
        row.detailJson = detailJson;
        row.createdAt = createdAt;
        queryMapper().insertMigrationRecord(row);
    }

    /** 将迁移记录标记为 MIGRATED。 */
    public void markMigrationMigrated(long id, long tenantId, String detailJson) {
        queryMapper().markMigrationMigrated(tenantId, id, detailJson);
    }

    /** 迁移运行中实例的定义指针。 */
    public void updateDefinitionForMigration(long tenantId, long id, long definitionId, int definitionVersion,
                                             LocalDateTime updatedAt) {
        instanceMapper().updateDefinitionForMigration(tenantId, id, definitionId, definitionVersion, updatedAt);
    }

    /** 结束运行中实例；返回实际更新的行数。 */
    public int finalizeInstance(long tenantId, long id, String status, String finishAction, String reason,
                                LocalDateTime endTime, LocalDateTime updatedAt) {
        return instanceMapper().finalizeInstance(tenantId, id, status, finishAction, reason, endTime, updatedAt);
    }

    private static Map<String, Object> briefMap(InstancePo row) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", row.id);
        result.put("processInstanceId", row.processInstanceId);
        result.put("status", row.status);
        return result;
    }

    private static Map<String, Object> instanceMap(InstancePo row) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", row.id);
        result.put("tenantId", row.tenantId);
        result.put("businessType", row.businessType);
        result.put("businessKey", row.businessKey);
        result.put("businessTitle", row.businessTitle);
        result.put("modelKey", row.modelKey);
        result.put("definitionId", row.definitionId);
        result.put("definitionVersion", row.definitionVersion);
        result.put("processInstanceId", row.processInstanceId);
        result.put("startUserId", row.startUserId);
        result.put("startUserName", row.startUserName);
        result.put("status", row.status);
        result.put("statusReason", row.statusReason);
        result.put("startTime", row.startTime);
        result.put("endTime", row.endTime);
        result.put("finishAction", row.finishAction);
        result.put("variablesSnapshotJson", row.variablesSnapshotJson);
        result.put("subjectSnapshotJson", row.subjectSnapshotJson);
        result.put("formDataJson", row.formDataJson);
        result.put("idempotencyKey", row.idempotencyKey);
        result.put("createdAt", row.createdAt);
        result.put("updatedAt", row.updatedAt);
        return result;
    }
}
