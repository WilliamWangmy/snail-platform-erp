package com.snail.erp.approval.infrastructure.persistence.repository;

import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalAdhocSignMapper;
import com.snail.erp.approval.infrastructure.persistence.po.AdhocSignPo;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Repository;

/**
 * 审批加签计划仓储，封装加签新增、取消、暂存变量与条件通过更新。
 */
@Repository
public class ApprovalAdhocSignRepository {

    private final ApprovalPersistence persistence;

    public ApprovalAdhocSignRepository(ApprovalPersistence persistence) {
        this.persistence = persistence;
    }

    /** 后加签前暂存原办理人的变量。 */
    public int holdAfterSigns(long tenantId, String taskId, String heldVariablesJson) {
        return mapper().holdAfterSigns(tenantId, taskId, heldVariablesJson);
    }

    /** 撤销任务上全部待处理加签计划。 */
    public int cancelPending(long tenantId, String taskId, LocalDateTime finishedAt) {
        return mapper().cancelPending(tenantId, taskId, finishedAt);
    }

    /** 新增待处理加签计划。 */
    public int insertSign(long id, long tenantId, long instanceId, String taskId, String nodeKey, String signType,
                          String signerUserId, String signerName, String originalOperatorId, String comment,
                          String createdBy, LocalDateTime createdAt) {
        return mapper().insertSign(id, tenantId, instanceId, taskId, nodeKey, signType, signerUserId, signerName,
                originalOperatorId, comment, createdBy, createdAt);
    }

    /** 按租户与主键查询减签所需计划信息。 */
    public Map<String, Object> findPlanById(long tenantId, long id) {
        return toPlanMap(mapper().selectPlanById(tenantId, id));
    }

    /** 按租户、任务与加签人查询最早的待处理计划。 */
    public Map<String, Object> findPendingPlan(long tenantId, String taskId, String signerUserId) {
        return toPlanMap(mapper().selectPendingPlan(tenantId, taskId, signerUserId));
    }

    /** 按计划主键撤销加签。 */
    public int cancelById(long tenantId, long id, LocalDateTime finishedAt) {
        return mapper().cancelById(tenantId, id, finishedAt);
    }

    /** 查询指定加签人在任务上最早的待处理计划（含暂存变量）。 */
    public Map<String, Object> findPendingBySigner(long tenantId, String taskId, String signerUserId) {
        return toHeldMap(mapper().selectPendingBySigner(tenantId, taskId, signerUserId));
    }

    /** 查询任务上最早的待处理计划，可按加签类型过滤（含暂存变量）。 */
    public Map<String, Object> findFirstPending(long tenantId, String taskId, String signType) {
        return toHeldMap(mapper().selectFirstPending(tenantId, taskId, signType));
    }

    /** 后加签条件通过。 */
    public int approveAfter(long tenantId, long id, LocalDateTime finishedAt) {
        return mapper().approveAfter(tenantId, id, finishedAt);
    }

    /** 前加签条件通过并写入意见与变量。 */
    public int approveBefore(long tenantId, long id, String comment, String heldVariablesJson,
                             LocalDateTime finishedAt) {
        return mapper().approveBefore(tenantId, id, comment, heldVariablesJson, finishedAt);
    }

    private ApprovalAdhocSignMapper mapper() {
        return persistence.mapper(ApprovalAdhocSignMapper.class);
    }

    private static Map<String, Object> toPlanMap(AdhocSignPo po) {
        if (po == null) {
            return null;
        }
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", po.id);
        item.put("instanceId", po.instanceId);
        item.put("taskId", po.engineTaskId);
        item.put("signType", po.signType);
        item.put("signerUserId", po.signerUserId);
        item.put("originalOperatorId", po.originalOperatorId);
        item.put("status", po.status);
        return item;
    }

    private static Map<String, Object> toHeldMap(AdhocSignPo po) {
        if (po == null) {
            return null;
        }
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", po.id);
        item.put("originalOperatorId", po.originalOperatorId);
        item.put("signerUserId", po.signerUserId);
        item.put("signType", po.signType);
        item.put("heldVariablesJson", po.heldVariablesJson);
        return item;
    }
}
