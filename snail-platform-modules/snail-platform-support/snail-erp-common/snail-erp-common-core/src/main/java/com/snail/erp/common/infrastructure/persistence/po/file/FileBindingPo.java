package com.snail.erp.common.infrastructure.persistence.po.file;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;

/**
 * 文件与业务对象绑定关系持久化对象，对应 common_file_binding。
 */
@TableName("common_file_binding")
public class FileBindingPo {

    /** 主键。 */
    @TableId(type = IdType.AUTO)
    public Long id;
    /** 租户 ID。 */
    public Long tenantId;
    /** 文件对象 ID。 */
    public Long fileId;
    /** 业务类型稳定编码。 */
    public String bizType;
    /** 业务对象 ID 字符串。 */
    public String bizId;
    /** 用途编码。 */
    public String usageType;
    /** 绑定的操作者 ID。 */
    public Long createdBy;
    /** 绑定时间 UTC。 */
    public Instant createTime;

    /** @return 主键 */
    public Long getId() { return id; }
    /** @param id 主键 */
    public void setId(Long id) { this.id = id; }
    /** @return 租户 ID */
    public Long getTenantId() { return tenantId; }
    /** @param tenantId 租户 ID */
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    /** @return 文件 ID */
    public Long getFileId() { return fileId; }
    /** @param fileId 文件 ID */
    public void setFileId(Long fileId) { this.fileId = fileId; }
    /** @return 业务类型 */
    public String getBizType() { return bizType; }
    /** @param bizType 业务类型 */
    public void setBizType(String bizType) { this.bizType = bizType; }
    /** @return 业务对象 ID */
    public String getBizId() { return bizId; }
    /** @param bizId 业务对象 ID */
    public void setBizId(String bizId) { this.bizId = bizId; }
    /** @return 用途编码 */
    public String getUsageType() { return usageType; }
    /** @param usageType 用途编码 */
    public void setUsageType(String usageType) { this.usageType = usageType; }
    /** @return 绑定操作者 ID */
    public Long getCreatedBy() { return createdBy; }
    /** @param createdBy 绑定操作者 ID */
    public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }
    /** @return 绑定时间 */
    public Instant getCreateTime() { return createTime; }
    /** @param createTime 绑定时间 */
    public void setCreateTime(Instant createTime) { this.createTime = createTime; }
}
