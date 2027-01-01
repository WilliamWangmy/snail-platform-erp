package com.snail.erp.common.infrastructure.persistence.repository;

import com.snail.erp.common.application.notify.model.InboxMessageData;
import com.snail.erp.common.application.notify.model.NotifyInboxData;
import com.snail.erp.common.application.repository.NotifyInboxRepository;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyInboxMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyInboxPo;
import com.snail.erp.common.infrastructure.persistence.po.notify.row.InboxMessageRow;
import com.snail.erp.common.config.CommonPersistence;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Repository;

/**
 * 站内通知收件箱持久化仓库实现：基于 MyBatis-Plus Mapper 完成收件箱读写及联表投影转换。
 */
@Repository
public class NotifyInboxRepositoryImpl implements NotifyInboxRepository {

    /** 收件箱 Mapper。 */
    private final NotifyInboxMapper inboxMapper;

    /**
     * 创建收件箱仓库实现。
     *
     * @param persistence common 模块持久化门面
     */
    public NotifyInboxRepositoryImpl(CommonPersistence persistence) {
        this.inboxMapper = persistence.mapper(NotifyInboxMapper.class);
    }

    @Override
    public NotifyInboxData selectByMessageAndUser(long tenantId, long messageId, long userId) {
        return toData(inboxMapper.selectByMessageAndUser(tenantId, messageId, userId));
    }

    @Override
    public void insertInbox(NotifyInboxData data) {
        NotifyInboxPo po = new NotifyInboxPo();
        BeanUtils.copyProperties(data, po);
        inboxMapper.insert(po);
        data.id = po.id;
    }

    @Override
    public List<InboxMessageData> selectInboxMessages(long tenantId, long userId, Instant now, boolean unreadOnly,
                                                      String category, boolean hasCursor, Instant cursorTime,
                                                      long cursorId, int limit) {
        return inboxMapper.selectInboxMessages(tenantId, userId, now, unreadOnly, category, hasCursor,
                cursorTime, cursorId, limit).stream().map(NotifyInboxRepositoryImpl::toData).toList();
    }

    @Override
    public InboxMessageData selectOwnMessage(long tenantId, long userId, long id, Instant now) {
        return toData(inboxMapper.selectOwnMessage(tenantId, userId, id, now));
    }

    @Override
    public int markRead(long tenantId, long userId, long id, Instant now) {
        return inboxMapper.markRead(tenantId, userId, id, now);
    }

    @Override
    public int markAllRead(long tenantId, long userId, String category, Instant now) {
        return inboxMapper.markAllRead(tenantId, userId, category, now);
    }

    @Override
    public int archive(long tenantId, long userId, long id, Instant now) {
        return inboxMapper.archive(tenantId, userId, id, now);
    }

    @Override
    public int softDelete(long tenantId, long userId, long id, Instant now) {
        return inboxMapper.softDelete(tenantId, userId, id, now);
    }

    @Override
    public int countOwnRow(long tenantId, long userId, long id) {
        return inboxMapper.countOwnRow(tenantId, userId, id);
    }

    @Override
    public long countUnread(long tenantId, long userId, Instant now) {
        return inboxMapper.countUnread(tenantId, userId, now);
    }

    /**
     * 收件箱 PO 转应用数据。
     */
    private static NotifyInboxData toData(NotifyInboxPo po) {
        if (po == null) {
            return null;
        }
        NotifyInboxData data = new NotifyInboxData();
        BeanUtils.copyProperties(po, data);
        return data;
    }

    /**
     * 联表投影行转应用层模型。
     */
    private static InboxMessageData toData(InboxMessageRow row) {
        if (row == null) {
            return null;
        }
        InboxMessageData data = new InboxMessageData();
        BeanUtils.copyProperties(row, data);
        return data;
    }
}
