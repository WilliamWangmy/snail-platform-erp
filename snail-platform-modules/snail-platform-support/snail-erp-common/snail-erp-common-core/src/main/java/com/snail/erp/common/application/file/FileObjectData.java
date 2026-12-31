package com.snail.erp.common.application.file;

import java.time.Instant;

/**
 * 文件对象应用层数据模型，由持久层仓库转换返回，不暴露持久化 PO。
 */
public class FileObjectData {

    /** 主键。 */
    public Long id;
    /** 租户 ID。 */
    public Long tenantId;
    /** 存储提供方。 */
    public String storageProvider;
    /** 存储桶。 */
    public String storageBucket;
    /** 对象 Key。 */
    public String objectKey;
    /** 原始文件名。 */
    public String originalName;
    /** 扩展名。 */
    public String extension;
    /** 内容类型。 */
    public String contentType;
    /** 文件大小字节数。 */
    public Long sizeBytes;
    /** SHA-256 摘要。 */
    public String sha256;
    /** 文件状态。 */
    public String status;
    /** 上传人 ID。 */
    public Long uploaderId;
    /** 上传会话过期时间。 */
    public Instant expireAt;
    /** 可用时间。 */
    public Instant availableAt;
    /** 删除时间。 */
    public Instant deletedAt;
    /** 删除原因。 */
    public String deleteReason;
    /** 物理对象删除时间。 */
    public Instant objectDeletedAt;
    /** 创建时间。 */
    public Instant createTime;
    /** 更新时间。 */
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
    /** @return 对象 Key */
    public String getObjectKey() { return objectKey; }
    /** @param objectKey 对象 Key */
    public void setObjectKey(String objectKey) { this.objectKey = objectKey; }
    /** @return 原始文件名 */
    public String getOriginalName() { return originalName; }
    /** @param originalName 原始文件名 */
    public void setOriginalName(String originalName) { this.originalName = originalName; }
    /** @return 扩展名 */
    public String getExtension() { return extension; }
    /** @param extension 扩展名 */
    public void setExtension(String extension) { this.extension = extension; }
    /** @return 内容类型 */
    public String getContentType() { return contentType; }
    /** @param contentType 内容类型 */
    public void setContentType(String contentType) { this.contentType = contentType; }
    /** @return 文件大小 */
    public Long getSizeBytes() { return sizeBytes; }
    /** @param sizeBytes 文件大小 */
    public void setSizeBytes(Long sizeBytes) { this.sizeBytes = sizeBytes; }
    /** @return SHA-256 摘要 */
    public String getSha256() { return sha256; }
    /** @param sha256 SHA-256 摘要 */
    public void setSha256(String sha256) { this.sha256 = sha256; }
    /** @return 文件状态 */
    public String getStatus() { return status; }
    /** @param status 文件状态 */
    public void setStatus(String status) { this.status = status; }
    /** @return 上传人 ID */
    public Long getUploaderId() { return uploaderId; }
    /** @param uploaderId 上传人 ID */
    public void setUploaderId(Long uploaderId) { this.uploaderId = uploaderId; }
    /** @return 上传会话过期时间 */
    public Instant getExpireAt() { return expireAt; }
    /** @param expireAt 上传会话过期时间 */
    public void setExpireAt(Instant expireAt) { this.expireAt = expireAt; }
    /** @return 可用时间 */
    public Instant getAvailableAt() { return availableAt; }
    /** @param availableAt 可用时间 */
    public void setAvailableAt(Instant availableAt) { this.availableAt = availableAt; }
    /** @return 删除时间 */
    public Instant getDeletedAt() { return deletedAt; }
    /** @param deletedAt 删除时间 */
    public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }
    /** @return 删除原因 */
    public String getDeleteReason() { return deleteReason; }
    /** @param deleteReason 删除原因 */
    public void setDeleteReason(String deleteReason) { this.deleteReason = deleteReason; }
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
