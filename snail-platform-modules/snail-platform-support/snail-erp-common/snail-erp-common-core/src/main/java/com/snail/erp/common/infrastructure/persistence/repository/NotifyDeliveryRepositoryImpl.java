package com.snail.erp.common.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.snail.erp.common.application.notify.model.NotifyDeliveryData;
import com.snail.erp.common.application.repository.NotifyDeliveryRepository;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyDeliveryMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyDeliveryPo;
import com.snail.erp.common.config.CommonPersistence;
import java.time.Instant;
import java.util.List;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Repository;

/**
 * 通知投递持久化仓库实现：基于 MyBatis-Plus Mapper 完成投递读写与 PO 转换。
 */
@Repository
public class NotifyDeliveryRepositoryImpl implements NotifyDeliveryRepository {

    /** 通知投递 Mapper。 */
    private final NotifyDeliveryMapper deliveryMapper;

    /**
     * 创建投递仓库实现。
     *
     * @param persistence common 模块持久化门面
     */
    public NotifyDeliveryRepositoryImpl(CommonPersistence persistence) {
        this.deliveryMapper = persistence.mapper(NotifyDeliveryMapper.class);
    }

    @Override
    public NotifyDeliveryData selectByIdAndTenant(long tenantId, long id) {
        return toData(deliveryMapper.selectByIdAndTenant(tenantId, id));
    }

    @Override
    public void insertDelivery(NotifyDeliveryData data) {
        NotifyDeliveryPo po = new NotifyDeliveryPo();
        BeanUtils.copyProperties(data, po);
        deliveryMapper.insert(po);
        data.id = po.id;
    }

    @Override
    public List<NotifyDeliveryData> selectDispatchable(long tenantId, long messageId, Instant now) {
        return deliveryMapper.selectDispatchable(tenantId, messageId, now).stream()
                .map(NotifyDeliveryRepositoryImpl::toData).toList();
    }

    @Override
    public int casToSending(long tenantId, long id, String fromStatus, int expectedVersion, Instant now) {
        return deliveryMapper.casToSending(tenantId, id, fromStatus, expectedVersion, now);
    }

    @Override
    public int markSent(long tenantId, long id, Instant now) {
        return deliveryMapper.markSent(tenantId, id, now);
    }

    @Override
    public int markFailed(long tenantId, long id, String status, Instant nextRetryAt, String lastError,
                          Instant now) {
        return deliveryMapper.markFailed(tenantId, id, status, nextRetryAt, lastError, now);
    }

    @Override
    public int resetForRetry(long tenantId, long id, int expectedVersion, Instant now) {
        return deliveryMapper.resetForRetry(tenantId, id, expectedVersion, now);
    }

    @Override
    public long countByMessage(long tenantId, long messageId) {
        return deliveryMapper.countByMessage(tenantId, messageId);
    }

    @Override
    public long countByMessageAndStatus(long tenantId, long messageId, String status) {
        return deliveryMapper.countByMessageAndStatus(tenantId, messageId, status);
    }

    @Override
    public List<Long> selectDueRetryMessageIds(long tenantId, Instant now, int limit) {
        return deliveryMapper.selectDueRetryMessageIds(tenantId, now, limit);
    }

    @Override
    public int recoverStuckSending(long tenantId, Instant before, Instant now) {
        return deliveryMapper.recoverStuckSending(tenantId, before, now);
    }

    @Override
    public int cancelPendingByMessage(long tenantId, long messageId, Instant now) {
        return deliveryMapper.cancelPendingByMessage(tenantId, messageId, now);
    }

    @Override
    public List<NotifyDeliveryData> listByMessage(long tenantId, long messageId) {
        QueryWrapper<NotifyDeliveryPo> wrapper = new QueryWrapper<>();
        wrapper.eq("tenant_id", tenantId).eq("message_id", messageId).orderByAsc("id");
        return deliveryMapper.selectList(wrapper).stream().map(NotifyDeliveryRepositoryImpl::toData).toList();
    }

    @Override
    public List<NotifyDeliveryData> listDeliveries(long tenantId, Long messageId, String status, String channel) {
        QueryWrapper<NotifyDeliveryPo> wrapper = new QueryWrapper<>();
        wrapper.eq("tenant_id", tenantId);
        if (messageId != null) {
            wrapper.eq("message_id", messageId);
        }
        if (status != null && !status.isBlank()) {
            wrapper.eq("status", status);
        }
        if (channel != null && !channel.isBlank()) {
            wrapper.eq("channel", channel);
        }
        wrapper.orderByDesc("id");
        return deliveryMapper.selectList(wrapper).stream().map(NotifyDeliveryRepositoryImpl::toData).toList();
    }

    /**
     * 投递 PO 转应用数据。
     */
    private static NotifyDeliveryData toData(NotifyDeliveryPo po) {
        if (po == null) {
            return null;
        }
        NotifyDeliveryData data = new NotifyDeliveryData();
        BeanUtils.copyProperties(po, data);
        return data;
    }
}
