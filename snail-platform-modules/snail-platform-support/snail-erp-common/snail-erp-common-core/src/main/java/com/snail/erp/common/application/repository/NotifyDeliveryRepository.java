package com.snail.erp.common.application.repository;

import com.snail.erp.common.application.notify.model.NotifyDeliveryData;
import java.time.Instant;
import java.util.List;

/**
 * 通知投递持久化仓库接口。
 */
public interface NotifyDeliveryRepository {

    /**
     * 按租户与主键查询投递记录。
     *
     * @return 投递数据，不存在时返回 null
     */
    NotifyDeliveryData selectByIdAndTenant(long tenantId, long id);

    /**
     * 新增投递记录并回填主键。
     *
     * @param data 投递数据
     */
    void insertDelivery(NotifyDeliveryData data);

    /**
     * 查询某消息下可分发（待发送或到点重试）的投递记录。
     *
     * @return 可分发投递列表
     */
    List<NotifyDeliveryData> selectDispatchable(long tenantId, long messageId, Instant now);

    /**
     * 按状态与版本 CAS 置为发送中。
     *
     * @return 更新行数
     */
    int casToSending(long tenantId, long id, String fromStatus, int expectedVersion, Instant now);

    /**
     * 标记投递成功。
     *
     * @return 更新行数
     */
    int markSent(long tenantId, long id, Instant now);

    /**
     * 标记投递失败或重试等待。
     *
     * @return 更新行数
     */
    int markFailed(long tenantId, long id, String status, Instant nextRetryAt, String lastError, Instant now);

    /**
     * 重置失败/死信投递以便重试。
     *
     * @return 更新行数
     */
    int resetForRetry(long tenantId, long id, int expectedVersion, Instant now);

    /**
     * 统计某消息的投递总数。
     *
     * @return 投递总数
     */
    long countByMessage(long tenantId, long messageId);

    /**
     * 统计某消息指定状态的投递数。
     *
     * @return 投递数
     */
    long countByMessageAndStatus(long tenantId, long messageId, String status);

    /**
     * 查询到点可重试的消息主键列表。
     *
     * @return 消息主键列表
     */
    List<Long> selectDueRetryMessageIds(long tenantId, Instant now, int limit);

    /**
     * 回收超时停留在发送中的投递。
     *
     * @return 更新行数
     */
    int recoverStuckSending(long tenantId, Instant before, Instant now);

    /**
     * 取消某消息下待发送与重试等待的投递。
     *
     * @return 更新行数
     */
    int cancelPendingByMessage(long tenantId, long messageId, Instant now);

    /**
     * 查询某消息的全部投递记录（按主键升序）。
     *
     * @return 投递列表
     */
    List<NotifyDeliveryData> listByMessage(long tenantId, long messageId);

    /**
     * 按条件查询投递记录（按主键倒序）。
     *
     * @param messageId 消息主键（可空）
     * @param status 投递状态（可空）
     * @param channel 通道（可空）
     * @return 投递列表
     */
    List<NotifyDeliveryData> listDeliveries(long tenantId, Long messageId, String status, String channel);
}
