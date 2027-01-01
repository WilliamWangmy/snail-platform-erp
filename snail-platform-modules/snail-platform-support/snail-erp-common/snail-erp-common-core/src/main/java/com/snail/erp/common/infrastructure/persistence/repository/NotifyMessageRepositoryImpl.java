package com.snail.erp.common.infrastructure.persistence.repository;

import com.snail.erp.common.application.notify.model.NotifyMessageData;
import com.snail.erp.common.application.repository.NotifyMessageRepository;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyMessageMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyMessagePo;
import com.snail.erp.common.config.CommonPersistence;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Repository;

/**
 * 通知消息持久化仓库实现：基于 MyBatis-Plus Mapper 完成消息读写与 PO 转换。
 */
@Repository
public class NotifyMessageRepositoryImpl implements NotifyMessageRepository {

    /** 通知消息 Mapper。 */
    private final NotifyMessageMapper messageMapper;

    /**
     * 创建消息仓库实现。
     *
     * @param persistence common 模块持久化门面
     */
    public NotifyMessageRepositoryImpl(CommonPersistence persistence) {
        this.messageMapper = persistence.mapper(NotifyMessageMapper.class);
    }

    @Override
    public NotifyMessageData selectByIdAndTenant(long tenantId, long id) {
        return toData(messageMapper.selectByIdAndTenant(tenantId, id));
    }

    @Override
    public NotifyMessageData selectByDedupe(long tenantId, String channel, String dedupeKey, String locale) {
        return toData(messageMapper.selectByDedupe(tenantId, channel, dedupeKey, locale));
    }

    @Override
    public void insertMessage(NotifyMessageData data) {
        NotifyMessagePo po = toPo(data);
        messageMapper.insert(po);
        data.id = po.id;
    }

    @Override
    public List<NotifyMessageData> selectDueScheduled(long tenantId, Instant now, int limit) {
        return messageMapper.selectDueScheduled(tenantId, now, limit).stream()
                .map(NotifyMessageRepositoryImpl::toData).toList();
    }

    @Override
    public List<NotifyMessageData> selectDueExpired(long tenantId, Instant now, int limit) {
        return messageMapper.selectDueExpired(tenantId, now, limit).stream()
                .map(NotifyMessageRepositoryImpl::toData).toList();
    }

    @Override
    public int casStatus(long tenantId, long id, String fromStatus, String toStatus, int expectedVersion,
                         Instant now) {
        return messageMapper.casStatus(tenantId, id, fromStatus, toStatus, expectedVersion, now);
    }

    @Override
    public int updateStatus(long tenantId, long id, String status, Instant now) {
        return messageMapper.updateStatus(tenantId, id, status, now);
    }

    /**
     * 消息 PO 转应用数据。
     */
    private static NotifyMessageData toData(NotifyMessagePo po) {
        if (po == null) {
            return null;
        }
        NotifyMessageData data = new NotifyMessageData();
        BeanUtils.copyProperties(po, data);
        return data;
    }

    /**
     * 应用数据转消息 PO。
     */
    private static NotifyMessagePo toPo(NotifyMessageData data) {
        NotifyMessagePo po = new NotifyMessagePo();
        BeanUtils.copyProperties(data, po);
        return po;
    }
}
