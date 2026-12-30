package com.snail.erp.approval.infrastructure.persistence.repository;

import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalSmallTimeoutMapper;
import com.snail.erp.approval.infrastructure.persistence.po.InstancePo;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;

/** 超时扫描仓储：供后台扫描线程显式按实例租户读写。 */
@Repository
public class ApprovalTimeoutRepository {

    private final ApprovalSmallTimeoutMapper mapper;

    public ApprovalTimeoutRepository(ApprovalPersistence persistence) {
        this.mapper = persistence.mapper(ApprovalSmallTimeoutMapper.class);
    }

    /** 查询运行中的流程实例（跨租户，最多 500 条）。 */
    public List<Map<String, Object>> runningInstances() {
        List<InstancePo> rows = mapper.selectRunning();
        List<Map<String, Object>> result = new ArrayList<>(rows.size());
        for (InstancePo po : rows) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", po.id);
            row.put("tenantId", po.tenantId);
            row.put("processInstanceId", po.processInstanceId);
            row.put("startUserId", po.startUserId);
            result.add(row);
        }
        return result;
    }

    /** 判断任务是否存在待处理加签。 */
    public boolean pendingAdhoc(long tenantId, String taskId) {
        Long count = mapper.countPendingAdhoc(tenantId, taskId);
        return count != null && count > 0;
    }

    /** 统计任务指定动作的记录数。 */
    public long countRecords(long tenantId, String taskId, String action) {
        Long count = mapper.countTaskRecords(tenantId, taskId, action);
        return count == null ? 0L : count;
    }

    /** 查询任务指定动作最近一次记录时间。 */
    public LocalDateTime lastRecordTime(long tenantId, String taskId, String action) {
        Timestamp value = mapper.maxRecordTime(tenantId, taskId, action);
        return value == null ? null : value.toLocalDateTime();
    }

    /** 回填超时升级记录目标处理人，返回受影响行数。 */
    public int updateEscalateTarget(long tenantId, String taskId, String targetUserId, String targetUserName) {
        return mapper.updateEscalateTarget(tenantId, taskId, targetUserId, targetUserName);
    }
}
