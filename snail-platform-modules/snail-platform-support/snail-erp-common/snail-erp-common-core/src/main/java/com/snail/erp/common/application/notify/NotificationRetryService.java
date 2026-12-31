package com.snail.erp.common.application.notify;

import com.snail.erp.common.api.error.CommonErrorCode;
import com.snail.erp.common.api.notify.DeliveryDto;
import com.snail.erp.common.api.notify.MessageDispatchPayload;
import com.snail.erp.common.application.notify.model.NotifyDeliveryData;
import com.snail.erp.common.application.notify.model.NotifyMessageData;
import com.snail.erp.common.application.repository.NotifyDeliveryRepository;
import com.snail.erp.common.application.repository.NotifyMessageRepository;
import com.snail.erp.common.config.CommonContext;
import com.snail.erp.common.config.CommonTransactions;
import com.snail.erp.common.infrastructure.event.CommonEventPublisher;
import com.snail.erp.common.infrastructure.event.CommonEventTypes;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.response.PageResult;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * 通知投递运维服务：查询消息投递记录，以及将 FAILED/DEAD 投递重置为 PENDING 并重新发布分发事件。
 */
@Service
public class NotificationRetryService {

    /** 消息状态：待分发。 */
    private static final String MSG_PENDING = "PENDING";
    /** 可重试的投递状态。 */
    private static final List<String> RETRYABLE = List.of("FAILED", "DEAD");

    /** 消息持久化仓库。 */
    private final NotifyMessageRepository messageRepository;
    /** 投递持久化仓库。 */
    private final NotifyDeliveryRepository deliveryRepository;
    /** 模块事务模板。 */
    private final CommonTransactions transactions;
    /** 可信上下文。 */
    private final CommonContext context;
    /** 事件发布适配器。 */
    private final CommonEventPublisher eventPublisher;

    /**
     * 创建投递运维服务。
     *
     * @param messageRepository 消息持久化仓库
     * @param deliveryRepository 投递持久化仓库
     * @param transactions 模块事务模板
     * @param context 可信上下文
     * @param eventPublisher 事件发布适配器
     */
    public NotificationRetryService(NotifyMessageRepository messageRepository,
                                    NotifyDeliveryRepository deliveryRepository,
                                    CommonTransactions transactions,
                                    CommonContext context, CommonEventPublisher eventPublisher) {
        this.messageRepository = messageRepository;
        this.deliveryRepository = deliveryRepository;
        this.transactions = transactions;
        this.context = context;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 查询消息的全部投递记录（按投递 ID 升序）。
     *
     * @param messageId 消息主键
     * @return 投递记录列表
     */
    public List<DeliveryDto> listByMessage(long messageId) {
        long tenantId = context.requireTenantId();
        return transactions.read(() -> {
            NotifyMessageData message = messageRepository.selectByIdAndTenant(tenantId, messageId);
            if (message == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_MESSAGE_NOT_FOUND);
            }
            return deliveryRepository.listByMessage(tenantId, messageId).stream()
                    .map(NotificationRetryService::toDto).toList();
        });
    }

    /**
     * 分页查询投递记录（脱敏摘要），支持按消息、状态、通道过滤。
     *
     * @param messageId 消息主键（可空）
     * @param status 投递状态（可空）
     * @param channel 通道（可空）
     * @param page 页码（空或小于 1 按 1）
     * @param size 每页数量（空或小于 1 按 20，最大 100）
     * @return 分页投递记录
     */
    public PageResult<DeliveryDto> listDeliveries(Long messageId, String status, String channel,
                                                  Integer page, Integer size) {
        long tenantId = context.requireTenantId();
        int pageNo = page == null || page < 1 ? 1 : page;
        int pageSize = size == null || size < 1 ? 20 : Math.min(size, 100);
        return transactions.read(() -> {
            List<NotifyDeliveryData> all = deliveryRepository.listDeliveries(tenantId, messageId, status, channel);
            int from = Math.min((pageNo - 1) * pageSize, all.size());
            int to = Math.min(from + pageSize, all.size());
            List<DeliveryDto> items = all.subList(from, to).stream().map(NotificationRetryService::toDto).toList();
            return PageResult.of(items, all.size(), pageNo, pageSize);
        });
    }

    /**
     * 运维重试：仅 FAILED/DEAD 投递可重置为 PENDING（清零尝试次数），并发布消息分发事件。
     *
     * @param deliveryId 投递主键
     * @return 重置后的投递记录
     */
    public DeliveryDto retryFailed(long deliveryId) {
        long tenantId = context.requireTenantId();
        Instant now = context.now();
        return transactions.execute(() -> {
            NotifyDeliveryData delivery = deliveryRepository.selectByIdAndTenant(tenantId, deliveryId);
            if (delivery == null) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_DELIVERY_NOT_FOUND);
            }
            if (!RETRYABLE.contains(delivery.status)) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_DELIVERY_NOT_RETRYABLE);
            }
            int reset = deliveryRepository.resetForRetry(tenantId, deliveryId, delivery.version, now);
            if (reset == 0) {
                throw new BizException(CommonErrorCode.COMMON_NOTIFY_DELIVERY_NOT_RETRYABLE);
            }
            NotifyMessageData message = messageRepository.selectByIdAndTenant(tenantId, delivery.messageId);
            if (message != null) {
                // 消息回到待分发，分发完成后由聚合逻辑重新计算最终状态
                messageRepository.updateStatus(tenantId, message.id, MSG_PENDING, now);
                eventPublisher.publish(CommonEventTypes.MESSAGE_DISPATCH, tenantId, message.id,
                        new MessageDispatchPayload(message.id, delivery.channel));
            }
            return toDto(deliveryRepository.selectByIdAndTenant(tenantId, deliveryId));
        });
    }

    /**
     * 投递 PO 转运维视图。
     *
     * @param po 投递 PO
     * @return 投递视图
     */
    private static DeliveryDto toDto(NotifyDeliveryData po) {
        return new DeliveryDto(po.id, po.messageId, po.recipientUserId, po.channel, po.status, po.attemptCount,
                po.nextRetryAt, po.lastError, po.sentAt, po.createTime, po.updateTime);
    }
}
