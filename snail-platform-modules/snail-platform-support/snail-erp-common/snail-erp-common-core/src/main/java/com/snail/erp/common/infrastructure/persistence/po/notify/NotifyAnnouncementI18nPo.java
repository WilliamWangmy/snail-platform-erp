package com.snail.erp.common.infrastructure.persistence.po.notify;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;

/**
 * 公告多语言内容持久化对象，对应 common_notify_announcement_i18n。
 */
@TableName("common_notify_announcement_i18n")
public class NotifyAnnouncementI18nPo {

    /** 主键。 */
    @TableId(type = IdType.AUTO)
    public Long id;
    /** 租户 ID。 */
    public Long tenantId;
    /** 公告 ID。 */
    public Long announcementId;
    /** 语言标签。 */
    public String locale;
    /** 纯文本标题。 */
    public String title;
    /** 清洗后的富文本正文。 */
    public String content;
    /** 创建时间 UTC。 */
    public Instant createTime;
    /** 更新时间 UTC。 */
    public Instant updateTime;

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
    /** @return 语言标签 */
    public String getLocale() { return locale; }
    /** @param locale 语言标签 */
    public void setLocale(String locale) { this.locale = locale; }
    /** @return 标题 */
    public String getTitle() { return title; }
    /** @param title 标题 */
    public void setTitle(String title) { this.title = title; }
    /** @return 正文 */
    public String getContent() { return content; }
    /** @param content 正文 */
    public void setContent(String content) { this.content = content; }
    /** @return 创建时间 */
    public Instant getCreateTime() { return createTime; }
    /** @param createTime 创建时间 */
    public void setCreateTime(Instant createTime) { this.createTime = createTime; }
    /** @return 更新时间 */
    public Instant getUpdateTime() { return updateTime; }
    /** @param updateTime 更新时间 */
    public void setUpdateTime(Instant updateTime) { this.updateTime = updateTime; }
}
