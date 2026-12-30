package com.snail.erp.common.infrastructure.persistence.po.notify;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;

/**
 * 公告附件关联持久化对象，对应 common_notify_announcement_file。
 */
@TableName("common_notify_announcement_file")
public class NotifyAnnouncementFilePo {

    /** 主键。 */
    @TableId(type = IdType.AUTO)
    public Long id;
    /** 租户 ID。 */
    public Long tenantId;
    /** 公告 ID。 */
    public Long announcementId;
    /** 文件对象 ID。 */
    public Long fileId;
    /** 排序号，小值靠前。 */
    public Integer sortOrder;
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
    /** @return 文件 ID */
    public Long getFileId() { return fileId; }
    /** @param fileId 文件 ID */
    public void setFileId(Long fileId) { this.fileId = fileId; }
    /** @return 排序号 */
    public Integer getSortOrder() { return sortOrder; }
    /** @param sortOrder 排序号 */
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
    /** @return 创建时间 */
    public Instant getCreateTime() { return createTime; }
    /** @param createTime 创建时间 */
    public void setCreateTime(Instant createTime) { this.createTime = createTime; }
}
