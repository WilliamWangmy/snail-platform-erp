package com.snail.erp.common.infrastructure.persistence.po.notify;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;

/**
 * 用户通知偏好持久化对象，对应 common_notify_preference。
 */
@TableName("common_notify_preference")
public class NotifyPreferencePo {

    /** 主键。 */
    @TableId(type = IdType.AUTO)
    public Long id;
    /** 租户 ID。 */
    public Long tenantId;
    /** 用户 ID。 */
    public Long userId;
    /** 通知分类。 */
    public String category;
    /** 是否接收站内信：1 开启 0 关闭。 */
    public Integer inAppEnabled;
    /** 创建时间 UTC。 */
    public Instant createTime;
    /** 更新时间 UTC。 */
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
    /** @return 用户 ID */
    public Long getUserId() { return userId; }
    /** @param userId 用户 ID */
    public void setUserId(Long userId) { this.userId = userId; }
    /** @return 通知分类 */
    public String getCategory() { return category; }
    /** @param category 通知分类 */
    public void setCategory(String category) { this.category = category; }
    /** @return 是否开启站内信 */
    public Integer getInAppEnabled() { return inAppEnabled; }
    /** @param inAppEnabled 是否开启站内信 */
    public void setInAppEnabled(Integer inAppEnabled) { this.inAppEnabled = inAppEnabled; }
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
