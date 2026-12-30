package com.snail.erp.common.infrastructure.persistence.po.notify;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;

/**
 * 公告已读持久化对象，对应 common_notify_announcement_read。
 */
@TableName("common_notify_announcement_read")
public class NotifyAnnouncementReadPo {

    /** 主键。 */
    @TableId(type = IdType.AUTO)
    public Long id;
    /** 租户 ID。 */
    public Long tenantId;
    /** 公告 ID。 */
    public Long announcementId;
    /** 已读用户 ID。 */
    public Long userId;
    /** 首次已读时间 UTC。 */
    public Instant readAt;
    /** 创建时间 UTC。 */
    public Instant createTime;

    /** @return 主键 */
    public Long getId() { return id; }
    /** @param id 主键 */
    public void setId(Long id) { this.id = id; }
    /** @return 租户 ID */
    public Long getTenantId() { return tenantId; }
    /** @param tenantId 租户 ID */
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    /** @return 公告 ID */
    public Long getAnnouncementId() { return announcementId; }
    /** @param announcementId 公告 ID */
    public void setAnnouncementId(Long announcementId) { this.announcementId = announcementId; }
    /** @return 用户 ID */
    public Long getUserId() { return userId; }
    /** @param userId 用户 ID */
    public void setUserId(Long userId) { this.userId = userId; }
    /** @return 已读时间 */
    public Instant getReadAt() { return readAt; }
    /** @param readAt 已读时间 */
    public void setReadAt(Instant readAt) { this.readAt = readAt; }
    /** @return 创建时间 */
    public Instant getCreateTime() { return createTime; }
    /** @param createTime 创建时间 */
    public void setCreateTime(Instant createTime) { this.createTime = createTime; }
}
