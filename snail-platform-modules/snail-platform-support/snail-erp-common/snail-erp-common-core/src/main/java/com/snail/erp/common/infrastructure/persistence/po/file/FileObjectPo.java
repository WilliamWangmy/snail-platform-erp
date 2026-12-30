package com.snail.erp.common.infrastructure.persistence.po.file;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.Instant;

/**
 * 文件对象元数据持久化对象，对应 common_file_object；不保存文件正文。
 */
@TableName("common_file_object")
public class FileObjectPo {

    /** 主键。 */
    @TableId(type = IdType.AUTO)
    public Long id;
    /** 租户 ID。 */
    public Long tenantId;
    /** 存储驱动标识，默认 S3。 */
    public String storageProvider;
    /** 存储桶。 */
    public String storageBucket;
    /** 对象 Key，不在日志与接口中暴露。 */
    public String objectKey;
    /** 原始文件名。 */
    public String originalName;
    /** 规范化小写扩展名。 */
    public String extension;
    /** 规范化 Media Type。 */
    public String contentType;
    /** 文件大小（字节），完成确认后以 HEAD 实际值为准。 */
    public Long sizeBytes;
    /** 内容摘要，P0 留空。 */
    public String sha256;
    /** 状态 INIT/AVAILABLE/REJECTED/DELETED。 */
    public String status;
    /** 上传人 ID。 */
    public Long uploaderId;
    /** 上传会话过期时间 UTC。 */
    public Instant expireAt;
    /** 完成确认时间 UTC。 */
    public Instant availableAt;
    /** 软删除时间 UTC。 */
    public Instant deletedAt;
    /** 删除原因 USER_DELETE/ADMIN_DELETE/UPLOAD_EXPIRED/REJECTED。 */
    public String deleteReason;
    /** 对象物理删除完成时间 UTC。 */
    public Instant objectDeletedAt;
    /** 创建时间 UTC。 */
    public Instant createTime;
    /** 更新时间 UTC。 */
    public Instant updateTime;
    /** 版本号，每次状态或元数据变更手工加一。 */
    public Integer version;

    /** @return 主键 */
    public Long getId() { return id; }
    /** @param id 主键 */
    public void setId(Long id) { this.id = id; }
    /** @return 租户 ID */
    public Long getTenantId() { return tenantId; }
    /** @param tenantId 租户 ID */
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    /** @return 存储驱动 */
    public String getStorageProvider() { return storageProvider; }
    /** @param storageProvider 存储驱动 */
    public void setStorageProvider(String storageProvider) { this.storageProvider = storageProvider; }
    /** @return 存储桶 */
    public String getStorageBucket() { return storageBucket; }
    /** @param storageBucket 存储桶 */
    public void setStorageBucket(String storageBucket) { this.storageBucket = storageBucket; }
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
    /** @return Media Type */
    public String getContentType() { return contentType; }
    /** @param contentType Media Type */
    public void setContentType(String contentType) { this.contentType = contentType; }
    /** @return 文件大小 */
    public Long getSizeBytes() { return sizeBytes; }
    /** @param sizeBytes 文件大小 */
    public void setSizeBytes(Long sizeBytes) { this.sizeBytes = sizeBytes; }
    /** @return 内容摘要 */
    public String getSha256() { return sha256; }
    /** @param sha256 内容摘要 */
    public void setSha256(String sha256) { this.sha256 = sha256; }
    /** @return 状态 */
    public String getStatus() { return status; }
    /** @param status 状态 */
    public void setStatus(String status) { this.status = status; }
    /** @return 上传人 ID */
    public Long getUploaderId() { return uploaderId; }
    /** @param uploaderId 上传人 ID */
    public void setUploaderId(Long uploaderId) { this.uploaderId = uploaderId; }
    /** @return 会话过期时间 */
    public Instant getExpireAt() { return expireAt; }
    /** @param expireAt 会话过期时间 */
    public void setExpireAt(Instant expireAt) { this.expireAt = expireAt; }
    /** @return 完成确认时间 */
    public Instant getAvailableAt() { return availableAt; }
    /** @param availableAt 完成确认时间 */
    public void setAvailableAt(Instant availableAt) { this.availableAt = availableAt; }
    /** @return 软删除时间 */
    public Instant getDeletedAt() { return deletedAt; }
    /** @param deletedAt 软删除时间 */
    public void setDeletedAt(Instant deletedAt) { this.deletedAt = deletedAt; }
    /** @return 删除原因 */
    public String getDeleteReason() { return deleteReason; }
    /** @param deleteReason 删除原因 */
    public void setDeleteReason(String deleteReason) { this.deleteReason = deleteReason; }
    /** @return 对象物理删除时间 */
    public Instant getObjectDeletedAt() { return objectDeletedAt; }
    /** @param objectDeletedAt 对象物理删除时间 */
    public void setObjectDeletedAt(Instant objectDeletedAt) { this.objectDeletedAt = objectDeletedAt; }
    /** @return 创建时间 */
    public Instant getCreateTime() { return createTime; }
    /** @param createTime 创建时间 */
    public void setCreateTime(Instant createTime) { this.createTime = createTime; }
    /** @return 更新时间 */
    public Instant getUpdateTime() { return updateTime; }
    /** @param updateTime 更新时间 */
    public void setUpdateTime(Instant updateTime) { this.updateTime = updateTime; }
    /** @return 版本号 */
    public Integer getVersion() { return version; }
    /** @param version 版本号 */
    public void setVersion(Integer version) { this.version = version; }
}
