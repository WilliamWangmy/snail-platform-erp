package com.snail.erp.common.infrastructure.persistence.po.notify;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;

/**
 * 用户站内信收件箱持久化对象，对应 common_notify_inbox。
 */
@TableName("common_notify_inbox")
public class NotifyInboxPo {

    /** 主键。 */
    @TableId(type = IdType.AUTO)
    public Long id;
    /** 租户 ID。 */
    public Long tenantId;
    /** 通知消息 ID。 */
    public Long messageId;
    /** 收件用户 ID。 */
    public Long recipientUserId;
    /** 首次已读时间 UTC。 */
    public Instant readAt;
    /** 归档时间 UTC。 */
    public Instant archivedAt;
    /** 软删除时间 UTC。 */
    public Instant deletedAt;
    /** 入箱时间 UTC。 */
    public Instant createTime;
    /** 最后更新时间 UTC。 */
    public Instant updateTime;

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
    /** @return 已读时间 */
    public Instant getReadAt() { return readAt; }
    /** @param readAt 已读时间 */
    public void setReadAt(Instant readAt) { this.readAt = readAt; }
    /** @return 归档时间 */
    public Instant getArchivedAt() { return archivedAt; }
    /** @param archivedAt 归档时间 */
    public void setArchivedAt(Instant archivedAt) { this.archivedAt = archivedAt; }
    /** @return 软删除时间 */
    public Instant getDeletedAt() { return deletedAt; }
    /** @param deletedAt 软删除时间 */
    public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }
    /** @return 入箱时间 */
    public Instant getCreateTime() { return createTime; }
    /** @param createTime 入箱时间 */
    public void setCreateTime(Instant createTime) { this.createTime = createTime; }
    /** @return 更新时间 */
    public Instant getUpdateTime() { return updateTime; }
    /** @param updateTime 更新时间 */
    public void setUpdateTime(Instant updateTime) { this.updateTime = updateTime; }
}
