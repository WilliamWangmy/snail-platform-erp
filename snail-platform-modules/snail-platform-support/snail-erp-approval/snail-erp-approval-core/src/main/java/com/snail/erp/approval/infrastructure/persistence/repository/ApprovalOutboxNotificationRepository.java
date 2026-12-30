package com.snail.erp.approval.infrastructure.persistence.repository;

import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalOutboxNotificationMapper;
import com.snail.erp.approval.infrastructure.persistence.po.NotificationPo;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;

/** 审批通知 Repository，封装通知 Mapper 并输出与原行查询一致的 Map。 */
@Repository
public class ApprovalOutboxNotificationRepository {

    private final ApprovalOutboxNotificationMapper mapper;

    public ApprovalOutboxNotificationRepository(ApprovalPersistence persistence) {
        this.mapper = persistence.mapper(ApprovalOutboxNotificationMapper.class);
    }

    /**
     * 判断租户内是否已存在相同去重键的通知。
     *
     * @param tenantId 租户 ID
     * @param dedupKey 去重键
     * @return 已存在返回 true
     */
    public boolean existsByDedupKey(long tenantId, String dedupKey) {
        return mapper.countByTenantAndDedupKey(tenantId, dedupKey) > 0;
    }

    /**
     * 写入一条待投递通知。
     *
     * @param id 主键
     * @param tenantId 租户 ID
     * @param userId 接收用户
     * @param channel 通道
     * @param type 通知类型
     * @param title 标题
     * @param content 内容
     * @param refType 关联类型
     * @param refId 关联 ID
     * @param status 初始状态
     * @param retryCount 初始重试次数
     * @param dedupKey 去重键，可为 null
     * @param createdAt 创建时间
     */
    public void insertNotification(long id, long tenantId, String userId, String channel, String type,
                                   String title, String content, String refType, String refId,
                                   String status, int retryCount, String dedupKey, LocalDateTime createdAt) {
        mapper.insertNotification(id, tenantId, userId, channel, type, title, content, refType, refId,
                status, retryCount, dedupKey, createdAt);
    }

    /**
     * 跨租户扫描待投递通知，仅供中继任务使用。
     *
     * @param maxRetries 重试次数上限
     * @return 通知行 Map 列表
     */
    public List<Map<String, Object>> findPendingForRelay(int maxRetries) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (NotificationPo po : mapper.selectPendingNotifications(maxRetries)) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", po.id);
            row.put("tenantId", po.tenantId);
            row.put("userId", po.userId);
            row.put("channel", po.channel);
            row.put("title", po.title);
            row.put("content", po.content);
            row.put("retryCount", po.retryCount);
            rows.add(row);
        }
        return rows;
    }

    /**
     * 按主键与租户标记通知已发送成功。
     *
     * @param id 通知主键
     * @param tenantId 租户 ID
     * @param sentAt 发送时间
     * @return 影响行数
     */
    public int markSent(long id, long tenantId, LocalDateTime sentAt) {
        return mapper.markNotificationSent(id, tenantId, sentAt);
    }

    /**
     * 按主键与租户记录通知投递状态与重试次数。
     *
     * @param id 通知主键
     * @param tenantId 租户 ID
     * @param status 更新后的状态
     * @param retryCount 重试次数
     * @return 影响行数
     */
    public int markFailed(long id, long tenantId, String status, int retryCount) {
        return mapper.markNotificationFailed(id, tenantId, status, retryCount);
    }
}
