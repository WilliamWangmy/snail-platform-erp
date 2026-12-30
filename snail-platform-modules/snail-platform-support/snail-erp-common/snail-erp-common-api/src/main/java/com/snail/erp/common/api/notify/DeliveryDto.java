package com.snail.erp.common.api.notify;

import java.time.Instant;

/**
 * 投递记录运维视图；仅含脱敏后的失败摘要，不含消息正文。
 *
 * @param id 投递主键
 * @param messageId 消息 ID
 * @param recipientUserId 收件用户 ID
 * @param channel 通道
 * @param status PENDING/SENDING/SENT/RETRY_WAIT/FAILED/DEAD/CANCELLED
 * @param attemptCount 已尝试次数
 * @param nextRetryAt 下次重试时间 UTC，可空
 * @param lastError 最近一次失败摘要（脱敏截断），可空
 * @param sentAt 成功送达时间 UTC，可空
 * @param createTime 创建时间 UTC
 * @param updateTime 更新时间 UTC
 */
public record DeliveryDto(
        Long id,
        Long messageId,
        Long recipientUserId,
        String channel,
        String status,
        Integer attemptCount,
        Instant nextRetryAt,
        String lastError,
        Instant sentAt,
        Instant createTime,
        Instant updateTime) {
}
