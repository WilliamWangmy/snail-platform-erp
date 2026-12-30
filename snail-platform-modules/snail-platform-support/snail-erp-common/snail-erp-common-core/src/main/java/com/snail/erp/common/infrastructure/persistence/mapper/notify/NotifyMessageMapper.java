package com.snail.erp.common.infrastructure.persistence.mapper.notify;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyMessagePo;
import java.time.Instant;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 通知消息快照 Mapper；状态迁移使用条件更新避免并发覆盖。
 */
@Mapper
public interface NotifyMessageMapper extends BaseMapper<NotifyMessagePo> {

    /**
     * 按主键与租户查询消息。
     *
     * @param tenantId 租户 ID
     * @param id 消息主键
     * @return 消息或 null
     */
    @Select("SELECT * FROM common_notify_message WHERE tenant_id = #{tenantId} AND id = #{id}")
    NotifyMessagePo selectByIdAndTenant(@Param("tenantId") long tenantId, @Param("id") long id);

    /**
     * 按幂等键查询消息；dedupeKey 为空时不应调用。
     *
     * @param tenantId 租户 ID
     * @param channel 通道
     * @param dedupeKey 幂等键
     * @param locale 实际渲染语言
     * @return 消息或 null
     */
    @Select("SELECT * FROM common_notify_message WHERE tenant_id = #{tenantId} AND channel = #{channel} "
            + "AND dedupe_key = #{dedupeKey} AND locale = #{locale}")
    NotifyMessagePo selectByDedupe(@Param("tenantId") long tenantId, @Param("channel") String channel,
                                   @Param("dedupeKey") String dedupeKey, @Param("locale") String locale);

    /**
     * 查询到期的定时消息（SCHEDULED 且 scheduled_at <= now）。
     *
     * @param tenantId 租户 ID
     * @param now 当前时刻
     * @param limit 单批数量
     * @return 到期消息列表
     */
    @Select("SELECT * FROM common_notify_message WHERE tenant_id = #{tenantId} AND status = 'SCHEDULED' "
            + "AND scheduled_at IS NOT NULL AND scheduled_at <= #{now} ORDER BY id ASC LIMIT #{limit}")
    List<NotifyMessagePo> selectDueScheduled(@Param("tenantId") long tenantId, @Param("now") Instant now,
                                             @Param("limit") int limit);

    /**
     * CAS 迁移消息状态。
     *
     * @param tenantId 租户 ID
     * @param id 消息主键
     * @param fromStatus 期望原状态
     * @param toStatus 目标状态
     * @param expectedVersion 期望乐观锁版本
     * @param now 当前时刻
     * @return 更新行数
     */
    @Update("UPDATE common_notify_message SET status = #{toStatus}, update_time = #{now}, version = version + 1 "
            + "WHERE tenant_id = #{tenantId} AND id = #{id} AND status = #{fromStatus} AND version = #{expectedVersion}")
    int casStatus(@Param("tenantId") long tenantId, @Param("id") long id, @Param("fromStatus") String fromStatus,
                  @Param("toStatus") String toStatus, @Param("expectedVersion") int expectedVersion,
                  @Param("now") Instant now);

    /**
     * 直接更新消息状态（分发聚合结果写回）。
     *
     * @param tenantId 租户 ID
     * @param id 消息主键
     * @param status 目标状态
     * @param now 当前时刻
     * @return 更新行数
     */
    @Update("UPDATE common_notify_message SET status = #{status}, update_time = #{now}, version = version + 1 "
            + "WHERE tenant_id = #{tenantId} AND id = #{id}")
    int updateStatus(@Param("tenantId") long tenantId, @Param("id") long id, @Param("status") String status,
                     @Param("now") Instant now);

    /**
     * 查询已过期的待投递消息（PENDING/SCHEDULED 且 expire_at 已到）。
     *
     * @param tenantId 租户 ID
     * @param now 当前时刻
     * @param limit 单批数量
     * @return 已过期消息列表
     */
    @Select("SELECT * FROM common_notify_message WHERE tenant_id = #{tenantId} AND expire_at IS NOT NULL "
            + "AND expire_at <= #{now} AND status IN ('PENDING','RETRY_WAIT','SCHEDULED') ORDER BY id ASC LIMIT #{limit}")
    List<NotifyMessagePo> selectDueExpired(@Param("tenantId") long tenantId, @Param("now") Instant now,
                                           @Param("limit") int limit);
}
