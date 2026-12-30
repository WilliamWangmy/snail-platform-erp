package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.snail.erp.approval.infrastructure.persistence.po.NotificationPo;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 审批站内通知 Mapper。
 *
 * <p>通知写入可能来自无租户上下文的后台任务，中继需要跨租户扫描，因此统一忽略自动租户改写，
 * 所有语句均显式携带 tenant_id 条件或写入调用方给定的可信租户值。</p>
 */
@Mapper
public interface ApprovalOutboxNotificationMapper {

    /**
     * 按租户与去重键统计通知条数。
     *
     * @param tenantId 租户 ID
     * @param dedupKey 去重键
     * @return 已存在的条数
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(*) FROM erp_approval_notification "
            + "WHERE tenant_id = #{tenantId} AND dedup_key = #{dedupKey}")
    long countByTenantAndDedupKey(@Param("tenantId") long tenantId, @Param("dedupKey") String dedupKey);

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
     * @return 影响行数
     */
    @InterceptorIgnore(tenantLine = "true")
    @Insert("INSERT INTO erp_approval_notification (id, tenant_id, user_id, channel, type, title, content, "
            + "ref_type, ref_id, status, retry_count, dedup_key, created_at) "
            + "VALUES (#{id}, #{tenantId}, #{userId}, #{channel}, #{type}, #{title}, #{content}, "
            + "#{refType}, #{refId}, #{status}, #{retryCount}, #{dedupKey}, #{createdAt})")
    int insertNotification(@Param("id") long id,
                           @Param("tenantId") long tenantId,
                           @Param("userId") String userId,
                           @Param("channel") String channel,
                           @Param("type") String type,
                           @Param("title") String title,
                           @Param("content") String content,
                           @Param("refType") String refType,
                           @Param("refId") String refId,
                           @Param("status") String status,
                           @Param("retryCount") int retryCount,
                           @Param("dedupKey") String dedupKey,
                           @Param("createdAt") LocalDateTime createdAt);

    /**
     * 跨租户扫描待投递且未超过重试上限的通知，按创建时间升序最多 50 条，仅供中继任务使用。
     *
     * @param maxRetries 重试次数上限
     * @return 通知列表
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id, tenant_id, user_id, channel, title, content, retry_count "
            + "FROM erp_approval_notification WHERE status = 'PENDING' AND retry_count < #{maxRetries} "
            + "ORDER BY created_at LIMIT 50")
    List<NotificationPo> selectPendingNotifications(@Param("maxRetries") int maxRetries);

    /**
     * 按主键与租户标记通知已发送成功。
     *
     * @param id 通知主键
     * @param tenantId 租户 ID
     * @param sentAt 发送时间
     * @return 影响行数
     */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_notification SET status = 'SENT', sent_at = #{sentAt} "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND status = 'PENDING'")
    int markNotificationSent(@Param("id") long id,
                             @Param("tenantId") long tenantId,
                             @Param("sentAt") LocalDateTime sentAt);

    /**
     * 按主键与租户记录通知投递状态与重试次数。
     *
     * @param id 通知主键
     * @param tenantId 租户 ID
     * @param status 更新后的状态
     * @param retryCount 重试次数
     * @return 影响行数
     */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_notification SET status = #{status}, retry_count = #{retryCount} "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND status = 'PENDING'")
    int markNotificationFailed(@Param("id") long id,
                               @Param("tenantId") long tenantId,
                               @Param("status") String status,
                               @Param("retryCount") int retryCount);
}
