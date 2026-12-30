package com.snail.erp.common.application.notify;

import com.snail.erp.common.config.CommonContext;
import com.snail.erp.common.config.CommonPersistence;
import com.snail.erp.common.config.CommonProperties;
import com.snail.erp.common.config.CommonTransactions;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyDeliveryMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyInboxMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.notify.NotifyMessageMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyDeliveryPo;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyInboxPo;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyMessagePo;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

/**
 * 通知异步分发服务：消费分发事件，将 PENDING/RETRY_WAIT 投递以 CAS 迁移为 SENDING，写入站内信收件箱并聚合消息状态。
 *
 * <p>入箱使用「先查后插 + 唯一键冲突忽略」保证重复事件不重复入箱；单条投递失败时按最大重试次数标记
 * RETRY_WAIT（指数退避）或 DEAD，不影响同一消息其余收件人的投递。</p>
 */
@Service
public class NotificationDispatchService {

    /** 分发安全日志，仅记录标识与异常类型，不记录消息正文。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(NotificationDispatchService.class);

    /** P0 通道。 */
    private static final String CHANNEL_IN_APP = "IN_APP";
    /** 消息状态：待分发（仍有未完成投递）。 */
    private static final String MSG_PENDING = "PENDING";
    /** 消息状态：部分送达。 */
    private static final String MSG_PARTIAL = "PARTIAL";
    /** 消息状态：全部送达。 */
    private static final String MSG_SENT = "SENT";
    /** 消息状态：全部失败（含死信与取消）。 */
    private static final String MSG_FAILED = "FAILED";
    /** 消息状态：已取消（不再分发）。 */
    private static final String MSG_CANCELLED = "CANCELLED";
    /** 投递状态。 */
    /** 投递状态：分发中（CAS 抢占后的临时态）。 */
    private static final String DELIVERY_SENDING = "SENDING";
    /** 投递状态：已送达（已入收件箱）。 */
    private static final String DELIVERY_SENT = "SENT";
    /** 投递状态：失败（仍可自动/人工重试）。 */
    private static final String DELIVERY_FAILED = "FAILED";
    /** 投递状态：死信（重试次数耗尽，仅人工重试可恢复）。 */
    private static final String DELIVERY_DEAD = "DEAD";
    /** 投递状态：已取消（消息被取消）。 */
    private static final String DELIVERY_CANCELLED = "CANCELLED";
    /** 失败摘要最大长度。 */
    private static final int MAX_ERROR_LENGTH = 200;

    /** 持久化入口。 */
    private final CommonPersistence persistence;
    /** 模块事务模板。 */
    private final CommonTransactions transactions;
    /** 可信上下文。 */
    private final CommonContext context;
    /** 通知配置。 */
    private final CommonProperties properties;

    /**
     * 创建分发服务。
     *
     * @param persistence 持久化入口
     * @param transactions 模块事务模板
     * @param context 可信上下文
     * @param properties 配置属性
     */
    public NotificationDispatchService(CommonPersistence persistence, CommonTransactions transactions,
                                       CommonContext context, CommonProperties properties) {
        this.persistence = persistence;
        this.transactions = transactions;
        this.context = context;
        this.properties = properties;
    }

    /**
     * 分发指定消息（幂等：重复事件不会重复入箱、不会重复推进已送达投递）。
     *
     * @param messageId 消息主键
     */
    public void dispatch(long messageId) {
        long tenantId = context.requireTenantId();
        Instant now = context.now();
        transactions.execute(() -> {
            NotifyMessagePo message = messageMapper().selectByIdAndTenant(tenantId, messageId);
            if (message == null) {
                LOGGER.warn("notify dispatch skipped: message not found, messageId={}", messageId);
                return null;
            }
            if (MSG_CANCELLED.equals(message.status)) {
                return null;
            }
            if (message.scheduledAt != null && message.scheduledAt.isAfter(now)) {
                // 未到计划时间的消息不应被分发（事件早到或人工触发时直接跳过）
                return null;
            }
            List<NotifyDeliveryPo> deliveries = deliveryMapper().selectDispatchable(tenantId, messageId, now);
            for (NotifyDeliveryPo delivery : deliveries) {
                deliverOne(tenantId, message, delivery, now);
            }
            aggregateMessageStatus(tenantId, messageId, now);
            return null;
        });
    }

    /**
     * 处理单条投递：CAS 抢占 → 入箱 → 置 SENT；异常时记录失败状态并继续其余投递。
     *
     * @param tenantId 租户 ID
     * @param message 消息快照
     * @param delivery 待分发投递
     * @param now 当前时刻
     */
    private void deliverOne(long tenantId, NotifyMessagePo message, NotifyDeliveryPo delivery, Instant now) {
        int claimed = deliveryMapper().casToSending(tenantId, delivery.id, delivery.status, delivery.version, now);
        if (claimed == 0) {
            // 已被其他消费者/并发事件抢占，跳过避免重复入箱
            return;
        }
        try {
            if (CHANNEL_IN_APP.equals(delivery.channel)) {
                deliverInApp(tenantId, message, delivery.recipientUserId, now);
            }
            deliveryMapper().markSent(tenantId, delivery.id, now);
        } catch (RuntimeException ex) {
            // 失败隔离：记录脱敏摘要并置 RETRY_WAIT 或 DEAD，不影响该消息其他收件人
            int attempts = (delivery.attemptCount == null ? 0 : delivery.attemptCount) + 1;
            int maxAttempts = Math.max(properties.getNotify().getMaxRetryAttempts(), 1);
            boolean dead = attempts >= maxAttempts;
            Instant nextRetryAt = dead ? null : now.plus(retryBackoff(attempts));
            String error = summarizeError(ex);
            deliveryMapper().markFailed(tenantId, delivery.id, dead ? DELIVERY_DEAD : "RETRY_WAIT",
                    nextRetryAt, error, now);
            LOGGER.warn("notify delivery failed, deliveryId={} attempt={} dead={} error={}", delivery.id, attempts,
                    dead, error);
        }
    }

    /**
     * 写入站内信收件箱：唯一键 (message_id, recipient_user_id) 幂等。
     *
     * @param tenantId 租户 ID
     * @param message 消息快照
     * @param recipientUserId 收件用户 ID
     * @param now 当前时刻
     */
    private void deliverInApp(long tenantId, NotifyMessagePo message, Long recipientUserId, Instant now) {
        NotifyInboxPo existing = inboxMapper().selectByMessageAndUser(tenantId, message.id, recipientUserId);
        if (existing != null) {
            return;
        }
        NotifyInboxPo inbox = new NotifyInboxPo();
        inbox.tenantId = tenantId;
        inbox.messageId = message.id;
        inbox.recipientUserId = recipientUserId;
        inbox.createTime = now;
        inbox.updateTime = now;
        try {
            inboxMapper().insert(inbox);
        } catch (DuplicateKeyException ex) {
            // 并发/重复事件导致唯一键冲突：视为已入箱，保持幂等
            LOGGER.debug("notify inbox already exists, messageId={} userId={}", message.id, recipientUserId);
        }
    }

    /**
     * 按投递聚合结果更新消息状态：全部 SENT → SENT；部分 SENT → PARTIAL；全部失败终态 → FAILED；否则 PENDING。
     *
     * @param tenantId 租户 ID
     * @param messageId 消息主键
     * @param now 当前时刻
     */
    private void aggregateMessageStatus(long tenantId, long messageId, Instant now) {
        long total = deliveryMapper().countByMessage(tenantId, messageId);
        if (total == 0) {
            return;
        }
        long sent = deliveryMapper().countByMessageAndStatus(tenantId, messageId, DELIVERY_SENT);
        long dead = deliveryMapper().countByMessageAndStatus(tenantId, messageId, DELIVERY_DEAD);
        long failed = deliveryMapper().countByMessageAndStatus(tenantId, messageId, DELIVERY_FAILED);
        long cancelled = deliveryMapper().countByMessageAndStatus(tenantId, messageId, DELIVERY_CANCELLED);
        String target;
        if (sent == total) {
            target = MSG_SENT;
        } else if (sent > 0) {
            target = MSG_PARTIAL;
        } else if (dead + failed + cancelled == total) {
            target = MSG_FAILED;
        } else {
            target = MSG_PENDING;
        }
        NotifyMessagePo message = messageMapper().selectByIdAndTenant(tenantId, messageId);
        if (message != null && !target.equals(message.status)) {
            messageMapper().updateStatus(tenantId, messageId, target, now);
        }
    }

    /**
     * 计算第 attempts 次失败后的退避时长，数组耗尽后取最后一项。
     *
     * @param attempts 已尝试次数
     * @return 退避时长
     */
    private java.time.Duration retryBackoff(int attempts) {
        List<java.time.Duration> backoff = properties.getNotify().getRetryBackoff();
        if (backoff == null || backoff.isEmpty()) {
            return java.time.Duration.ofSeconds(30);
        }
        int index = Math.min(Math.max(attempts - 1, 0), backoff.size() - 1);
        java.time.Duration value = backoff.get(index);
        return value == null || value.isNegative() ? java.time.Duration.ofSeconds(30) : value;
    }

    /**
     * 生成脱敏失败摘要：仅异常类型与截断消息，不含正文变量。
     *
     * @param ex 异常
     * @return 摘要
     */
    private String summarizeError(RuntimeException ex) {
        String message = ex.getMessage();
        String text = ex.getClass().getSimpleName() + (message == null ? "" : ": " + message);
        String compact = text.replaceAll("\\s+", " ").trim();
        return compact.length() > MAX_ERROR_LENGTH ? compact.substring(0, MAX_ERROR_LENGTH) : compact;
    }

    /**
     * 判断通道是否为站内信（供调度/排查复用）。
     *
     * @param channel 通道
     * @return 是否站内信
     */
    public boolean isInApp(String channel) {
        return channel != null && CHANNEL_IN_APP.equals(channel.toUpperCase(Locale.ROOT));
    }

    /** @return 通知消息 Mapper */
    private NotifyMessageMapper messageMapper() {
        return persistence.mapper(NotifyMessageMapper.class);
    }

    /** @return 通知投递 Mapper */
    private NotifyDeliveryMapper deliveryMapper() {
        return persistence.mapper(NotifyDeliveryMapper.class);
    }

    /** @return 收件箱 Mapper */
    private NotifyInboxMapper inboxMapper() {
        return persistence.mapper(NotifyInboxMapper.class);
    }
}
