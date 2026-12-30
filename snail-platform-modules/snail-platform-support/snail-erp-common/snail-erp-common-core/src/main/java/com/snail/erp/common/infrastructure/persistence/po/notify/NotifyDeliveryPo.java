package com.snail.erp.common.infrastructure.persistence.po.notify;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;

/**
 * 通知投递记录持久化对象，对应 common_notify_delivery。
 */
@TableName("common_notify_delivery")
public class NotifyDeliveryPo {

    /** 主键。 */
    @TableId(type = IdType.AUTO)
    public Long id;
    /** 租户 ID。 */
    public Long tenantId;
    /** 通知消息 ID。 */
    public Long messageId;
    /** 收件用户 ID。 */
    public Long recipientUserId;
    /** 投递通道。 */
    public String channel;
    /** 投递状态。 */
    public String status;
    /** 已尝试次数。 */
    public Integer attemptCount;
    /** 下次重试时间 UTC。 */
    public Instant nextRetryAt;
    /** 最近一次失败摘要。 */
    public String lastError;
    /** 成功送达时间 UTC。 */
    public Instant sentAt;
    /** 创建时间 UTC。 */
    public Instant createTime;
    /** 最后更新时间 UTC。 */
    public Instant updateTime;
    /** 乐观锁版本。 */
    public Integer version;

    /** @return 主键 */
    public Long getId() { return id; }
    /** @param id 主键 */
    public void setId(Long id) { this.id = id; }
    /** @return 租户 ID */
    public Long getTenantId() { return tenantId; }
    /** @param tenantId 租户 ID */
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    /** @return 消息 ID */
    public Long getMessageId() { return messageId; }
    /** @param messageId 消息 ID */
    public void setMessageId(Long messageId) { this.messageId = messageId; }
    /** @return 收件用户 ID */
    public Long getRecipientUserId() { return recipientUserId; }
    /** @param recipientUserId 收件用户 ID */
    public void setRecipientUserId(Long recipientUserId) { this.recipientUserId = recipientUserId; }
    /** @return 通道 */
    public String getChannel() { return channel; }
    /** @param channel 通道 */
    public void setChannel(String channel) { this.channel = channel; }
    /** @return 投递状态 */
    public String getStatus() { return status; }
    /** @param status 投递状态 */
    public void setStatus(String status) { this.status = status; }
    /** @return 已尝试次数 */
    public Integer getAttemptCount() { return attemptCount; }
    /** @param attemptCount 已尝试次数 */
    public void setAttemptCount(Integer attemptCount) { this.attemptCount = attemptCount; }
    /** @return 下次重试时间 */
    public Instant getNextRetryAt() { return nextRetryAt; }
    /** @param nextRetryAt 下次重试时间 */
    public void setNextRetryAt(Instant nextRetryAt) { this.nextRetryAt = nextRetryAt; }
    /** @return 失败摘要 */
    public String getLastError() { return lastError; }
    /** @param lastError 失败摘要 */
    public void setLastError(String lastError) { this.lastError = lastError; }
    /** @return 送达时间 */
    public Instant getSentAt() { return sentAt; }
    /** @param sentAt 送达时间 */
    public void setSentAt(Instant sentAt) { this.sentAt = sentAt; }
    /** @return 创建时间 */
    public Instant getCreateTime() { return createTime; }
    /** @param createTime 创建时间 */
    public void setCreateTime(Instant createTime) { this.createTime = createTime; }
    /** @return 更新时间 */
    public Instant getUpdateTime() { return updateTime; }
    /** @param updateTime 更新时间 */
    public void setUpdateTime(Instant updateTime) { this.updateTime = updateTime; }
    /** @return 乐观锁版本 */
    public Integer getVersion() { return version; }
    /** @param version 乐观锁版本 */
    public void setVersion(Integer version) { this.version = version; }
}
