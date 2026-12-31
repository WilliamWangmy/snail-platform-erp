package com.snail.erp.common.application.notify;

import com.snail.erp.common.api.notify.MessageDispatchPayload;
import com.snail.erp.common.application.notify.model.NotifyMessageData;
import com.snail.erp.common.application.repository.NotifyDeliveryRepository;
import com.snail.erp.common.application.repository.NotifyMessageRepository;
import com.snail.erp.common.config.CommonContext;
import com.snail.erp.common.config.CommonProperties;
import com.snail.erp.common.config.CommonTransactions;
import com.snail.erp.common.infrastructure.event.CommonEventPublisher;
import com.snail.erp.common.infrastructure.event.CommonEventTypes;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/**
 * 通知调度器：扫描到期的定时消息、已过期的待投递消息与待重试的投递，推进状态并发布分发事件。
 *
 * <p>本类不自行启动定时线程；本地可通过 {@code CommonScheduledJobs} 周期调用
 * {@link #scanDueMessages()}，也可由外部调度或运维任务触发；所有推进均以 CAS 保证多实例并发安全。</p>
 */
@Component
public class NotificationScheduler {

    /** 卡在 SENDING 超过该秒数的投递视为失联并回收为待重试。 */
    private static final long STUCK_SENDING_SECONDS = 300L;

    /** 消息持久化仓库。 */
    private final NotifyMessageRepository messageRepository;
    /** 投递持久化仓库。 */
    private final NotifyDeliveryRepository deliveryRepository;
    /** 模块事务模板。 */
    private final CommonTransactions transactions;
    /** 可信上下文。 */
    private final CommonContext context;
    /** 通知配置。 */
    private final CommonProperties properties;
    /** 模块事件发布器（事务内写 outbox）。 */
    private final CommonEventPublisher eventPublisher;
    /** 消息分发服务。 */
    private final NotificationDispatchService dispatchService;

    /**
     * 创建通知调度器。
     *
     * @param messageRepository 消息持久化仓库
     * @param deliveryRepository 投递持久化仓库
     * @param transactions 模块事务模板
     * @param context 可信上下文
     * @param properties 配置属性
     * @param eventPublisher 事件发布器
     * @param dispatchService 消息分发服务
     */
    public NotificationScheduler(NotifyMessageRepository messageRepository,
                                 NotifyDeliveryRepository deliveryRepository,
                                 CommonTransactions transactions,
                                 CommonContext context, CommonProperties properties,
                                 CommonEventPublisher eventPublisher,
                                 NotificationDispatchService dispatchService) {
        this.messageRepository = messageRepository;
        this.deliveryRepository = deliveryRepository;
        this.transactions = transactions;
        this.context = context;
        this.properties = properties;
        this.eventPublisher = eventPublisher;
        this.dispatchService = dispatchService;
    }

    /**
     * 扫描并推进当前租户的到期任务（定时消息到点、过期取消、投递重试、失联投递回收）。
     *
     * @return 本次推进的任务数量
     */
    public int scanDueMessages() {
        long tenantId = context.requireTenantId();
        Instant now = context.now();
        int batch = Math.max(properties.getNotify().getDispatchBatchSize(), 1);
        int processed = 0;

        // 1. 到期的 SCHEDULED 消息：CAS 置 PENDING 后发布分发事件（定时消息在此时才发事件）
        List<NotifyMessageData> dueScheduled = transactions.read(
                () -> messageRepository.selectDueScheduled(tenantId, now, batch));
        for (NotifyMessageData po : dueScheduled) {
            boolean moved = transactions.execute(() -> {
                int n = messageRepository.casStatus(tenantId, po.getId(), "SCHEDULED", "PENDING",
                        po.getVersion() == null ? 0 : po.getVersion(), now);
                if (n == 0) {
                    return false;
                }
                eventPublisher.publish(CommonEventTypes.MESSAGE_DISPATCH, tenantId, po.getId(),
                        new MessageDispatchPayload(po.getId(), po.getChannel()));
                return true;
            });
            if (moved) {
                // 事件框架未启用时也能在本地推进；事件被消费时按幂等逻辑不会重复入箱
                dispatchService.dispatch(po.getId());
                processed++;
            }
        }

        // 2. 已过期的待投递消息：CAS 置 CANCELLED 并取消其待投递记录
        List<NotifyMessageData> dueExpired = transactions.read(
                () -> messageRepository.selectDueExpired(tenantId, now, batch));
        for (NotifyMessageData po : dueExpired) {
            boolean cancelled = transactions.execute(() -> {
                int n = messageRepository.casStatus(tenantId, po.getId(), po.getStatus(), "CANCELLED",
                        po.getVersion() == null ? 0 : po.getVersion(), now);
                if (n == 0) {
                    return false;
                }
                deliveryRepository.cancelPendingByMessage(tenantId, po.getId(), now);
                return true;
            });
            if (cancelled) {
                processed++;
            }
        }

        // 3. 到期的 RETRY_WAIT 投递：按消息去重后重新发布分发事件
        List<Long> retryMessageIds = transactions.read(
                () -> deliveryRepository.selectDueRetryMessageIds(tenantId, now, batch));
        Set<Long> distinctMessageIds = new LinkedHashSet<>(retryMessageIds);
        for (Long messageId : distinctMessageIds) {
            if (messageId == null) {
                continue;
            }
            boolean published = transactions.execute(() -> {
                NotifyMessageData message = messageRepository.selectByIdAndTenant(tenantId, messageId);
                if (message == null) {
                    return false;
                }
                eventPublisher.publish(CommonEventTypes.MESSAGE_DISPATCH, tenantId, messageId,
                        new MessageDispatchPayload(messageId, message.getChannel()));
                return true;
            });
            if (published) {
                dispatchService.dispatch(messageId);
                processed++;
            }
        }

        // 4. 回收长时间停留在 SENDING 的投递，避免进程中断导致投递永久卡死
        Instant stuckBefore = now.minusSeconds(STUCK_SENDING_SECONDS);
        Integer recovered = transactions.execute(
                () -> deliveryRepository.recoverStuckSending(tenantId, stuckBefore, now));
        if (recovered != null) {
            processed += recovered;
        }
        return processed;
    }
}
