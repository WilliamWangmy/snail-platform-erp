package com.snail.erp.common.infrastructure.persistence.mapper.notify;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyDeliveryPo;
import java.time.Instant;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 通知投递记录 Mapper；投递状态迁移使用 CAS 条件更新。
 */
@Mapper
public interface NotifyDeliveryMapper extends BaseMapper<NotifyDeliveryPo> {

    /**
     * 按主键与租户查询投递记录。
     *
     * @param tenantId 租户 ID
     * @param id 投递主键
     * @return 投递记录或 null
     */
    @Select("SELECT * FROM common_notify_delivery WHERE tenant_id = #{tenantId} AND id = #{id}")
    NotifyDeliveryPo selectByIdAndTenant(@Param("tenantId") long tenantId, @Param("id") long id);

    /**
     * 查询消息下当前可分发（PENDING 或已到期的 RETRY_WAIT）的投递记录。
     *
     * @param tenantId 租户 ID
     * @param messageId 消息 ID
     * @param now 当前时刻
     * @return 可分发投递列表
     */
    @Select("SELECT * FROM common_notify_delivery WHERE tenant_id = #{tenantId} AND message_id = #{messageId} "
            + "AND (status = 'PENDING' OR (status = 'RETRY_WAIT' "
            + "AND (next_retry_at IS NULL OR next_retry_at <= #{now}))) ORDER BY id ASC")
    List<NotifyDeliveryPo> selectDispatchable(@Param("tenantId") long tenantId,
                                              @Param("messageId") long messageId,
                                              @Param("now") Instant now);

    /**
     * CAS 将 PENDING/RETRY_WAIT 投递置为 SENDING 并递增尝试次数。
     *
     * @param tenantId 租户 ID
     * @param id 投递主键
     * @param fromStatus 期望原状态
     * @param expectedVersion 期望乐观锁版本
     * @param now 当前时刻
     * @return 更新行数
     */
    @Update("UPDATE common_notify_delivery SET status = 'SENDING', attempt_count = attempt_count + 1, "
            + "update_time = #{now}, version = version + 1 "
            + "WHERE tenant_id = #{tenantId} AND id = #{id} AND status = #{fromStatus} AND version = #{expectedVersion}")
    int casToSending(@Param("tenantId") long tenantId, @Param("id") long id, @Param("fromStatus") String fromStatus,
                     @Param("expectedVersion") int expectedVersion, @Param("now") Instant now);

    /**
     * 将 SENDING 投递标记为 SENT。
     *
     * @param tenantId 租户 ID
     * @param id 投递主键
     * @param now 送达时刻
     * @return 更新行数
     */
    @Update("UPDATE common_notify_delivery SET status = 'SENT', sent_at = #{now}, next_retry_at = NULL, "
            + "last_error = NULL, update_time = #{now}, version = version + 1 "
            + "WHERE tenant_id = #{tenantId} AND id = #{id} AND status = 'SENDING'")
    int markSent(@Param("tenantId") long tenantId, @Param("id") long id, @Param("now") Instant now);

    /**
     * 将 SENDING 投递标记为 RETRY_WAIT/FAILED/DEAD 等失败状态。
     *
     * @param tenantId 租户 ID
     * @param id 投递主键
     * @param status 目标失败状态
     * @param nextRetryAt 下次重试时间，可为 null
     * @param lastError 脱敏失败摘要
     * @param now 当前时刻
     * @return 更新行数
     */
    @Update("UPDATE common_notify_delivery SET status = #{status}, next_retry_at = #{nextRetryAt}, "
            + "last_error = #{lastError}, update_time = #{now}, version = version + 1 "
            + "WHERE tenant_id = #{tenantId} AND id = #{id} AND status = 'SENDING'")
    int markFailed(@Param("tenantId") long tenantId, @Param("id") long id, @Param("status") String status,
                   @Param("nextRetryAt") Instant nextRetryAt, @Param("lastError") String lastError,
                   @Param("now") Instant now);

    /**
     * 运维重试：CAS 将 FAILED/DEAD 投递重置为 PENDING 并清零尝试次数。
     *
     * @param tenantId 租户 ID
     * @param id 投递主键
     * @param expectedVersion 期望乐观锁版本
     * @param now 当前时刻
     * @return 更新行数
     */
    @Update("UPDATE common_notify_delivery SET status = 'PENDING', attempt_count = 0, next_retry_at = NULL, "
            + "last_error = NULL, update_time = #{now}, version = version + 1 "
            + "WHERE tenant_id = #{tenantId} AND id = #{id} AND status IN ('FAILED', 'DEAD') "
            + "AND version = #{expectedVersion}")
    int resetForRetry(@Param("tenantId") long tenantId, @Param("id") long id,
                      @Param("expectedVersion") int expectedVersion, @Param("now") Instant now);

    /**
     * 查询消息下指定状态的投递数量。
     *
     * @param tenantId 租户 ID
     * @param messageId 消息 ID
     * @param status 状态
     * @return 数量
     */
    @Select("SELECT COUNT(*) FROM common_notify_delivery WHERE tenant_id = #{tenantId} "
            + "AND message_id = #{messageId} AND status = #{status}")
    long countByMessageAndStatus(@Param("tenantId") long tenantId, @Param("messageId") long messageId,
                                 @Param("status") String status);

    /**
     * 查询消息下投递总数。
     *
     * @param tenantId 租户 ID
     * @param messageId 消息 ID
     * @return 总数
     */
    @Select("SELECT COUNT(*) FROM common_notify_delivery WHERE tenant_id = #{tenantId} AND message_id = #{messageId}")
    long countByMessage(@Param("tenantId") long tenantId, @Param("messageId") long messageId);

    /**
     * 查询存在到期重试投递的消息 ID。
     *
     * @param tenantId 租户 ID
     * @param now 当前时刻
     * @param limit 单批数量
     * @return 消息 ID 列表
     */
    @Select("SELECT DISTINCT message_id FROM common_notify_delivery WHERE tenant_id = #{tenantId} "
            + "AND status = 'RETRY_WAIT' AND (next_retry_at IS NULL OR next_retry_at <= #{now}) "
            + "ORDER BY message_id ASC LIMIT #{limit}")
    List<Long> selectDueRetryMessageIds(@Param("tenantId") long tenantId, @Param("now") Instant now,
                                        @Param("limit") int limit);

    /**
     * 回收超时仍处 SENDING 的投递，重置为 PENDING 以便重新分发。
     *
     * @param tenantId 租户 ID
     * @param before 判定超时的截止时刻（update_time 早于该值视为超时）
     * @param now 当前时刻
     * @return 更新行数
     */
    @Update("UPDATE common_notify_delivery SET status = 'PENDING', next_retry_at = NULL, update_time = #{now}, "
            + "version = version + 1 WHERE tenant_id = #{tenantId} AND status = 'SENDING' AND update_time < #{before}")
    int recoverStuckSending(@Param("tenantId") long tenantId, @Param("before") Instant before,
                            @Param("now") Instant now);

    /**
     * 取消消息下待分发的投递（定时消息已过期时调用）。
     *
     * @param tenantId 租户 ID
     * @param messageId 消息 ID
     * @param now 当前时刻
     * @return 更新行数
     */
    @Update("UPDATE common_notify_delivery SET status = 'CANCELLED', update_time = #{now}, version = version + 1 "
            + "WHERE tenant_id = #{tenantId} AND message_id = #{messageId} AND status IN ('PENDING', 'RETRY_WAIT')")
    int cancelPendingByMessage(@Param("tenantId") long tenantId, @Param("messageId") long messageId,
                               @Param("now") Instant now);
}
