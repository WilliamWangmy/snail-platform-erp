package com.snail.erp.common.application.repository;

import com.snail.erp.common.application.notify.model.NotifyMessageData;
import java.time.Instant;
import java.util.List;

/**
 * 通知消息持久化仓库接口。
 */
public interface NotifyMessageRepository {

    /**
     * 按租户与主键查询消息。
     *
     * @return 消息数据，不存在时返回 null
     */
    NotifyMessageData selectByIdAndTenant(long tenantId, long id);

    /**
     * 按幂等键查询消息。
     *
     * @return 消息数据，不存在时返回 null
     */
    NotifyMessageData selectByDedupe(long tenantId, String channel, String dedupeKey, String locale);

    /**
     * 新增消息并回填主键。
     *
     * @param data 消息数据
     */
    void insertMessage(NotifyMessageData data);

    /**
     * 查询到点的定时消息。
     *
     * @return 待调度消息列表
     */
    List<NotifyMessageData> selectDueScheduled(long tenantId, Instant now, int limit);

    /**
     * 查询已过期的待处理消息。
     *
     * @return 待取消消息列表
     */
    List<NotifyMessageData> selectDueExpired(long tenantId, Instant now, int limit);

    /**
     * 按状态与版本 CAS 更新消息状态。
     *
     * @return 更新行数
     */
    int casStatus(long tenantId, long id, String fromStatus, String toStatus, int expectedVersion, Instant now);

    /**
     * 直接更新消息状态。
     *
     * @return 更新行数
     */
    int updateStatus(long tenantId, long id, String status, Instant now);
}
