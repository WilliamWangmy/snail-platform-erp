package com.snail.erp.approval.infrastructure.persistence.repository;

import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalAdminOutboxMapper;
import com.snail.erp.approval.infrastructure.persistence.po.OutboxEventPo;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * 审批管理端发件箱仓储；用于作业列表与健康检查的租户级统计。
 */
@Component
public class ApprovalAdminOutboxRepository {

    /** 发件箱 Mapper 代理。 */
    private final ApprovalAdminOutboxMapper mapper;

    public ApprovalAdminOutboxRepository(ApprovalPersistence persistence) {
        this.mapper = persistence.mapper(ApprovalAdminOutboxMapper.class);
    }

    /**
     * 查询租户最近 100 条发件箱事件。
     *
     * @param tenantId 可信租户 ID
     * @return 发件箱行列表，键保持旧接口 snake_case
     */
    public List<Map<String, Object>> recentForJobs(long tenantId) {
        List<OutboxEventPo> rows = mapper.selectRecentForJobs(tenantId);
        List<Map<String, Object>> items = new ArrayList<>(rows.size());
        for (OutboxEventPo row : rows) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", row.id);
            item.put("event_id", row.eventId);
            item.put("event_type", row.eventType);
            item.put("aggregate_type", row.aggregateType);
            item.put("aggregate_id", row.aggregateId);
            item.put("status", row.status);
            item.put("retry_count", row.retryCount);
            item.put("next_retry_at", row.nextRetryAt);
            item.put("last_error", row.lastError);
            item.put("created_at", row.createdAt);
            item.put("sent_at", row.sentAt);
            items.add(item);
        }
        return items;
    }

    /**
     * 统计租户内待投递或失败的发件箱事件数量。
     *
     * @param tenantId 可信租户 ID
     * @return 待处理事件数
     */
    public long countPending(long tenantId) {
        return mapper.countPending(tenantId);
    }
}
