package com.snail.erp.approval.infrastructure.persistence.repository;

import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalOutboxMapper;
import com.snail.erp.approval.infrastructure.persistence.po.OutboxEventPo;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;

/** 审批事务发件箱 Repository，封装 Outbox 事件 Mapper 并输出与原行查询一致的 Map。 */
@Repository
public class ApprovalOutboxRepository {

    private final ApprovalOutboxMapper mapper;

    public ApprovalOutboxRepository(ApprovalPersistence persistence) {
        this.mapper = persistence.mapper(ApprovalOutboxMapper.class);
    }

    /**
     * 登记一条新的待投递事件。
     *
     * @param id 主键
     * @param tenantId 租户 ID
     * @param eventId 事件 ID
     * @param eventType 事件类型
     * @param eventVersion 事件版本
     * @param aggregateType 聚合类型
     * @param aggregateId 聚合 ID
     * @param payloadJson 事件信封 JSON
     * @param status 初始状态
     * @param retryCount 初始重试次数
     * @param createdAt 创建时间
     */
    public void insertEvent(long id, long tenantId, String eventId, String eventType, int eventVersion,
                            String aggregateType, String aggregateId, String payloadJson,
                            String status, int retryCount, LocalDateTime createdAt) {
        mapper.insertOutboxEvent(id, tenantId, eventId, eventType, eventVersion, aggregateType, aggregateId,
                payloadJson, status, retryCount, createdAt);
    }

    /**
     * 按主键跨租户读取事件，仅供中继任务使用。
     *
     * @param id 事件主键
     * @return 事件行 Map 或 null
     */
    public Map<String, Object> findById(long id) {
        return toRow(mapper.selectOutboxById(id));
    }

    /**
     * 按租户与主键读取事件。
     *
     * @param id 事件主键
     * @param tenantId 租户 ID
     * @return 事件行 Map 或 null
     */
    public Map<String, Object> findByIdAndTenant(long id, long tenantId) {
        return toRow(mapper.selectOutboxByIdAndTenant(id, tenantId));
    }

    /**
     * 查询到期待投递或租约已过期的事件主键。
     *
     * @param now 当前时间
     * @return 事件主键列表
     */
    public List<Long> findDueEventIds(LocalDateTime now) {
        return mapper.selectDueOutboxIds(now);
    }

    /**
     * 中继任务按状态与租约条件抢占事件。
     *
     * @param id 事件主键
     * @param tenantId 租户 ID
     * @param owner 租约持有者
     * @param leaseUntil 租约到期时间
     * @param now 当前时间
     * @return 抢占成功返回 1，否则 0
     */
    public int claimForRelay(long id, long tenantId, String owner, LocalDateTime leaseUntil, LocalDateTime now) {
        return mapper.claimOutboxForRelay(id, tenantId, owner, leaseUntil, now);
    }

    /**
     * 管理员强制重试时按租户与租约条件抢占事件。
     *
     * @param id 事件主键
     * @param tenantId 租户 ID
     * @param owner 租约持有者
     * @param leaseUntil 租约到期时间
     * @param now 当前时间
     * @return 抢占成功返回 1，否则 0
     */
    public int claimForRetry(long id, long tenantId, String owner, LocalDateTime leaseUntil, LocalDateTime now) {
        return mapper.claimOutboxForRetry(id, tenantId, owner, leaseUntil, now);
    }

    /**
     * 按主键与租约持有者标记事件已发送成功。
     *
     * @param id 事件主键
     * @param tenantId 租户 ID
     * @param owner 租约持有者
     * @param sentAt 发送时间
     * @return 影响行数
     */
    public int markSent(long id, long tenantId, String owner, LocalDateTime sentAt) {
        return mapper.markOutboxSent(id, tenantId, owner, sentAt);
    }

    /**
     * 按主键与租约持有者记录投递失败并释放租约。
     *
     * @param id 事件主键
     * @param tenantId 租户 ID
     * @param owner 租约持有者
     * @param status 失败后的状态
     * @param retryCount 重试次数
     * @param nextRetryAt 下次重试时间
     * @param lastError 截断后的错误信息
     * @return 影响行数
     */
    public int markFailed(long id, long tenantId, String owner, String status, int retryCount,
                          LocalDateTime nextRetryAt, String lastError) {
        return mapper.markOutboxFailed(id, tenantId, owner, status, retryCount, nextRetryAt, lastError);
    }

    private static Map<String, Object> toRow(OutboxEventPo po) {
        if (po == null) {
            return null;
        }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", po.id);
        row.put("tenantId", po.tenantId);
        row.put("eventId", po.eventId);
        row.put("eventType", po.eventType);
        row.put("aggregateType", po.aggregateType);
        row.put("aggregateId", po.aggregateId);
        row.put("payloadJson", po.payloadJson);
        row.put("status", po.status);
        row.put("retryCount", po.retryCount);
        return row;
    }
}
