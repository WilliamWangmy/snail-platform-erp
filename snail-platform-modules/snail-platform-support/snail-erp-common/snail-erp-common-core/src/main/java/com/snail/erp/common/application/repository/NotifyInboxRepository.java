package com.snail.erp.common.application.repository;

import com.snail.erp.common.application.notify.model.InboxMessageData;
import com.snail.erp.common.application.notify.model.NotifyInboxData;
import java.time.Instant;
import java.util.List;

/**
 * 站内通知收件箱持久化仓库接口。
 */
public interface NotifyInboxRepository {

    /**
     * 按消息与用户查询收件箱记录。
     *
     * @return 收件箱数据，不存在时返回 null
     */
    NotifyInboxData selectByMessageAndUser(long tenantId, long messageId, long userId);

    /**
     * 新增收件箱记录并回填主键。
     *
     * @param data 收件箱数据
     */
    void insertInbox(NotifyInboxData data);

    /**
     * 分页查询用户收件箱消息（游标分页）。
     *
     * @return 收件箱联表投影列表
     */
    List<InboxMessageData> selectInboxMessages(long tenantId, long userId, Instant now, boolean unreadOnly,
                                               String category, boolean hasCursor, Instant cursorTime, long cursorId,
                                               int limit);

    /**
     * 查询用户本人可见的指定收件箱消息。
     *
     * @return 收件箱联表投影，不存在时返回 null
     */
    InboxMessageData selectOwnMessage(long tenantId, long userId, long id, Instant now);

    /**
     * 标记单条消息已读。
     *
     * @return 更新行数
     */
    int markRead(long tenantId, long userId, long id, Instant now);

    /**
     * 批量标记用户消息已读。
     *
     * @return 更新行数
     */
    int markAllRead(long tenantId, long userId, String category, Instant now);

    /**
     * 归档收件箱消息。
     *
     * @return 更新行数
     */
    int archive(long tenantId, long userId, long id, Instant now);

    /**
     * 软删除收件箱消息。
     *
     * @return 更新行数
     */
    int softDelete(long tenantId, long userId, long id, Instant now);

    /**
     * 统计用户本人某收件箱记录是否存在。
     *
     * @return 记录数
     */
    int countOwnRow(long tenantId, long userId, long id);

    /**
     * 统计用户未读站内通知数。
     *
     * @return 未读数
     */
    long countUnread(long tenantId, long userId, Instant now);
}
