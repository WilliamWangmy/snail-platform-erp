package com.snail.erp.approval.infrastructure.persistence.repository;

import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalTaskMapper;
import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalTaskQueryMapper;
import com.snail.erp.approval.infrastructure.persistence.po.InstancePo;
import com.snail.erp.approval.infrastructure.persistence.po.TaskRecordPo;
import com.snail.erp.approval.infrastructure.persistence.row.ApprovalTaskDoneRow;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;

/**
 * 审批任务台账、已办/意见查询及任务办理所需摘要查询仓储。
 * <p>Map 结果显式按原 SQL 列别名与顺序组装，保留空值键，避免 MyBatis Map 省略空键导致契约变化。</p>
 */
@Repository
public class ApprovalTaskRepository {

    private final ApprovalPersistence persistence;

    public ApprovalTaskRepository(ApprovalPersistence persistence) {
        this.persistence = persistence;
    }

    /** 统计当前用户已办任务总数。 */
    public long countDone(long tenantId, String operatorId, String keyword) {
        return taskMapper().countDone(tenantId, operatorId, normalizeKeyword(keyword));
    }

    /** 分页查询当前用户已办任务。 */
    public List<Map<String, Object>> selectDone(long tenantId, String operatorId, String keyword, int limit, int offset) {
        List<ApprovalTaskDoneRow> rows = taskMapper().selectDone(tenantId, operatorId,
                normalizeKeyword(keyword), limit, offset);
        List<Map<String, Object>> result = new ArrayList<>(rows.size());
        for (ApprovalTaskDoneRow row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.id);
            item.put("instanceId", row.instanceId);
            item.put("businessTitle", row.businessTitle);
            item.put("businessType", row.businessType);
            item.put("businessKey", row.businessKey);
            item.put("instanceStatus", row.instanceStatus);
            item.put("taskId", row.taskId);
            item.put("taskName", row.taskName);
            item.put("action", row.action);
            item.put("comment", row.comment);
            item.put("targetUserId", row.targetUserId);
            item.put("targetUserName", row.targetUserName);
            item.put("occurrenceTime", row.occurrenceTime);
            item.put("createdAt", row.createdAt);
            result.add(item);
        }
        return result;
    }

    /** 统计已办角标数量。 */
    public long countDoneBadge(long tenantId, String operatorId) {
        return taskMapper().countDoneBadge(tenantId, operatorId);
    }

    /** 查询任务意见列表。 */
    public List<Map<String, Object>> selectComments(long tenantId, String taskId) {
        List<TaskRecordPo> rows = taskMapper().selectComments(tenantId, taskId);
        List<Map<String, Object>> result = new ArrayList<>(rows.size());
        for (TaskRecordPo row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.id);
            item.put("action", row.action);
            item.put("operatorId", row.operatorId);
            item.put("operatorName", row.operatorName);
            item.put("comment", row.comment);
            item.put("occurrenceTime", row.occurrenceTime);
            result.add(item);
        }
        return result;
    }

    /** 统计当前用户发起的运行中实例数。 */
    public long countRunningStarted(long tenantId, String userId) {
        return queryMapper().countRunningStarted(tenantId, userId);
    }

    /** 统计当前用户未读通知数。 */
    public long countUnreadNotifications(long tenantId, String userId) {
        return queryMapper().countUnreadNotifications(tenantId, userId);
    }

    /** 统计当前用户未读抄送数。 */
    public long countUnreadCc(long tenantId, String userId) {
        return queryMapper().countUnreadCc(tenantId, userId);
    }

    /** 按租户与引擎流程实例 ID 查询实例摘要。 */
    public Map<String, Object> findInstanceByProcess(long tenantId, String processInstanceId) {
        InstancePo po = queryMapper().selectInstanceByProcess(tenantId, processInstanceId);
        if (po == null) {
            return null;
        }
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", po.id);
        item.put("businessType", po.businessType);
        item.put("businessKey", po.businessKey);
        item.put("businessTitle", po.businessTitle);
        item.put("modelKey", po.modelKey);
        item.put("definitionId", po.definitionId);
        item.put("definitionVersion", po.definitionVersion);
        item.put("processInstanceId", po.processInstanceId);
        item.put("startUserId", po.startUserId);
        item.put("startUserName", po.startUserName);
        item.put("status", po.status);
        item.put("statusReason", po.statusReason);
        item.put("startTime", po.startTime);
        item.put("endTime", po.endTime);
        return item;
    }

    /** 按租户与流程定义主键查询 BPMN XML。 */
    public String findBpmnXml(long tenantId, long definitionId) {
        return queryMapper().selectBpmnXml(tenantId, definitionId);
    }

    private ApprovalTaskMapper taskMapper() {
        return persistence.mapper(ApprovalTaskMapper.class);
    }

    private ApprovalTaskQueryMapper queryMapper() {
        return persistence.mapper(ApprovalTaskQueryMapper.class);
    }

    private static String normalizeKeyword(String keyword) {
        return keyword == null || keyword.isBlank() ? null : keyword;
    }
}
