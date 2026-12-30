package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.snail.erp.approval.infrastructure.persistence.po.OutboxEventPo;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 审批事务发件箱 Mapper。
 *
 * <p>发布可能发生在无租户上下文的后台任务中，中继需要跨租户扫描，因此统一忽略自动租户改写，
 * 所有语句均显式携带 tenant_id 条件或写入调用方给定的可信租户值。</p>
 */
@Mapper
public interface ApprovalOutboxMapper {

    /** Outbox 事件查询列清单。 */
    String OUTBOX_COLUMNS = "id, tenant_id, event_id, event_type, aggregate_type, aggregate_id, payload_json, "
            + "status, retry_count";

    /**
     * 写入一条待投递的 Outbox 事件。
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
     * @return 影响行数
     */
    @InterceptorIgnore(tenantLine = "true")
    @Insert("INSERT INTO erp_approval_outbox_event (id, tenant_id, event_id, event_type, event_version, "
            + "aggregate_type, aggregate_id, payload_json, status, retry_count, created_at) "
            + "VALUES (#{id}, #{tenantId}, #{eventId}, #{eventType}, #{eventVersion}, #{aggregateType}, "
            + "#{aggregateId}, #{payloadJson}, #{status}, #{retryCount}, #{createdAt})")
    int insertOutboxEvent(@Param("id") long id,
                          @Param("tenantId") long tenantId,
                          @Param("eventId") String eventId,
                          @Param("eventType") String eventType,
                          @Param("eventVersion") int eventVersion,
                          @Param("aggregateType") String aggregateType,
                          @Param("aggregateId") String aggregateId,
                          @Param("payloadJson") String payloadJson,
                          @Param("status") String status,
                          @Param("retryCount") int retryCount,
                          @Param("createdAt") LocalDateTime createdAt);

    /**
     * 按主键跨租户读取 Outbox 事件，仅供中继任务使用。
     *
     * @param id 事件主键
     * @return 事件或 null
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT " + OUTBOX_COLUMNS + " FROM erp_approval_outbox_event WHERE id = #{id}")
    OutboxEventPo selectOutboxById(@Param("id") long id);

    /**
     * 按租户与主键读取 Outbox 事件。
     *
     * @param id 事件主键
     * @param tenantId 租户 ID
     * @return 事件或 null
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT " + OUTBOX_COLUMNS + " FROM erp_approval_outbox_event "
            + "WHERE id = #{id} AND tenant_id = #{tenantId}")
    OutboxEventPo selectOutboxByIdAndTenant(@Param("id") long id, @Param("tenantId") long tenantId);

    /**
     * 查询到期待投递或租约已过期的 Outbox 事件主键，按创建时间升序最多 50 条。
     *
     * @param now 当前时间
     * @return 事件主键列表
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id FROM erp_approval_outbox_event WHERE "
            + "((status IN ('NEW','FAILED') AND (next_retry_at IS NULL OR next_retry_at <= #{now})) "
            + "OR (status = 'PROCESSING' AND lease_until < #{now})) ORDER BY created_at LIMIT 50")
    List<Long> selectDueOutboxIds(@Param("now") LocalDateTime now);

    /**
     * 中继任务按状态与租约条件抢占事件（CAS）。
     *
     * @param id 事件主键
     * @param tenantId 租户 ID
     * @param owner 租约持有者
     * @param leaseUntil 租约到期时间
     * @param now 当前时间
     * @return 抢占成功返回 1，否则 0
     */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_outbox_event SET status = 'PROCESSING', lease_owner = #{owner}, "
            + "lease_until = #{leaseUntil} WHERE id = #{id} AND tenant_id = #{tenantId} "
            + "AND (((status IN ('NEW','FAILED')) AND (next_retry_at IS NULL OR next_retry_at <= #{now})) "
            + "OR (status = 'PROCESSING' AND lease_until < #{now}))")
    int claimOutboxForRelay(@Param("id") long id,
                            @Param("tenantId") long tenantId,
                            @Param("owner") String owner,
                            @Param("leaseUntil") LocalDateTime leaseUntil,
                            @Param("now") LocalDateTime now);

    /**
     * 管理员强制重试时按租户与租约条件抢占事件（CAS）。
     *
     * @param id 事件主键
     * @param tenantId 租户 ID
     * @param owner 租约持有者
     * @param leaseUntil 租约到期时间
     * @param now 当前时间
     * @return 抢占成功返回 1，否则 0
     */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_outbox_event SET status = 'PROCESSING', lease_owner = #{owner}, "
            + "lease_until = #{leaseUntil}, next_retry_at = NULL WHERE id = #{id} AND tenant_id = #{tenantId} "
            + "AND (status <> 'PROCESSING' OR lease_until IS NULL OR lease_until < #{now})")
    int claimOutboxForRetry(@Param("id") long id,
                            @Param("tenantId") long tenantId,
                            @Param("owner") String owner,
                            @Param("leaseUntil") LocalDateTime leaseUntil,
                            @Param("now") LocalDateTime now);

    /**
     * 按主键与租约持有者标记事件已发送成功。
     *
     * @param id 事件主键
     * @param tenantId 租户 ID
     * @param owner 租约持有者
     * @param sentAt 发送时间
     * @return 影响行数
     */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_outbox_event SET status = 'SENT', sent_at = #{sentAt}, next_retry_at = NULL, "
            + "lease_owner = NULL, lease_until = NULL, last_error = NULL "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND lease_owner = #{owner}")
    int markOutboxSent(@Param("id") long id,
                       @Param("tenantId") long tenantId,
                       @Param("owner") String owner,
                       @Param("sentAt") LocalDateTime sentAt);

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
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_outbox_event SET status = #{status}, retry_count = #{retryCount}, "
            + "next_retry_at = #{nextRetryAt}, lease_owner = NULL, lease_until = NULL, last_error = #{lastError} "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND lease_owner = #{owner}")
    int markOutboxFailed(@Param("id") long id,
                         @Param("tenantId") long tenantId,
                         @Param("owner") String owner,
                         @Param("status") String status,
                         @Param("retryCount") int retryCount,
                         @Param("nextRetryAt") LocalDateTime nextRetryAt,
                         @Param("lastError") String lastError);
}
