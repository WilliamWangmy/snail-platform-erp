package com.snail.erp.common.infrastructure.persistence.po.notify;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;

/**
 * 通知模板版本多语言内容持久化对象，对应 common_notify_template_i18n。
 */
@TableName("common_notify_template_i18n")
public class NotifyTemplateI18nPo {

    /** 主键。 */
    @TableId(type = IdType.AUTO)
    public Long id;
    /** 租户 ID。 */
    public Long tenantId;
    /** 模板版本 ID。 */
    public Long versionId;
    /** 语言标签。 */
    public String locale;
    /** 标题模板。 */
    public String subject;
    /** 正文模板。 */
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
    /** @return 版本 ID */
    public Long getVersionId() { return versionId; }
    /** @param versionId 版本 ID */
    public void setVersionId(Long versionId) { this.versionId = versionId; }
    /** @return 语言标签 */
    public String getLocale() { return locale; }
    /** @param locale 语言标签 */
    public void setLocale(String locale) { this.locale = locale; }
    /** @return 标题模板 */
    public String getSubject() { return subject; }
    /** @param subject 标题模板 */
    public void setSubject(String subject) { this.subject = subject; }
    /** @return 正文模板 */
    public String getContent() { return content; }
    /** @param content 正文模板 */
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
