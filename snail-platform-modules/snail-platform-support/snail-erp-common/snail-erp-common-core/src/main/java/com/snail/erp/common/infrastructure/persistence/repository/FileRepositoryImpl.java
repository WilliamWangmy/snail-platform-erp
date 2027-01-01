package com.snail.erp.common.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.snail.erp.common.api.file.FileBindingDto;
import com.snail.erp.common.application.file.FileObjectData;
import com.snail.erp.common.application.repository.FileRepository;
import com.snail.erp.common.infrastructure.persistence.mapper.file.FileBindingMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.file.FileObjectMapper;
import com.snail.erp.common.infrastructure.persistence.po.file.FileBindingPo;
import com.snail.erp.common.infrastructure.persistence.po.file.FileObjectPo;
import com.snail.erp.common.config.CommonPersistence;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Repository;

/**
 * 文件对象与业务绑定的持久化仓库实现，封装文件相关 Mapper、条件构造与 PO 转换。
 */
@Repository
public class FileRepositoryImpl implements FileRepository {

    /** 文件对象 Mapper。 */
    private final FileObjectMapper fileObjectMapper;
    /** 文件绑定 Mapper。 */
    private final FileBindingMapper fileBindingMapper;

    /**
     * 创建文件仓库实现。
     *
     * @param persistence common 模块持久化门面
     */
    public FileRepositoryImpl(CommonPersistence persistence) {
        this.fileObjectMapper = persistence.mapper(FileObjectMapper.class);
        this.fileBindingMapper = persistence.mapper(FileBindingMapper.class);
    }

    @Override
    public void insertObject(FileObjectData data) {
        FileObjectPo po = toObjectPo(data);
        fileObjectMapper.insert(po);
        data.id = po.id;
    }

    @Override
    public FileObjectData selectByIdAndTenant(long tenantId, long id) {
        return toObjectData(fileObjectMapper.selectByIdAndTenant(tenantId, id));
    }

    @Override
    public FileObjectData selectByIdAndTenantForUpdate(long tenantId, long id) {
        return toObjectData(fileObjectMapper.selectByIdAndTenantForUpdate(tenantId, id));
    }

    @Override
    public int markAvailable(long tenantId, long id, int currentVersion, Instant confirmedAt, long sizeBytes,
                             String contentType, String sha256) {
        UpdateWrapper<FileObjectPo> update = new UpdateWrapper<>();
        update.eq("tenant_id", tenantId).eq("id", id)
                .eq("status", "INIT").eq("version", currentVersion);
        update.set("status", "AVAILABLE")
                .set("available_at", confirmedAt)
                .set("size_bytes", sizeBytes)
                .set("content_type", contentType)
                .set("update_time", confirmedAt)
                .set("version", currentVersion + 1)
                .setSql("expire_at = NULL");
        if (sha256 != null) {
            update.set("sha256", sha256);
        }
        return fileObjectMapper.update(null, update);
    }

    @Override
    public int markUserDeleted(long tenantId, long id, String currentStatus, int currentVersion, Instant now,
                               String reason) {
        UpdateWrapper<FileObjectPo> update = new UpdateWrapper<>();
        update.eq("tenant_id", tenantId).eq("id", id)
                .eq("status", currentStatus).eq("version", currentVersion);
        update.set("status", "DELETED")
                .set("deleted_at", now)
                .set("delete_reason", reason)
                .set("update_time", now)
                .set("version", currentVersion + 1)
                .setSql("expire_at = NULL");
        return fileObjectMapper.update(null, update);
    }

    @Override
    public long countBindings(long tenantId, long fileId) {
        Long count = fileBindingMapper.selectCount(new QueryWrapper<FileBindingPo>()
                .eq("tenant_id", tenantId).eq("file_id", fileId));
        return count == null ? 0L : count;
    }

    @Override
    public boolean bindingExists(long tenantId, long fileId, String bizType, String bizId, String usageType) {
        Long count = fileBindingMapper.selectCount(new QueryWrapper<FileBindingPo>()
                .eq("tenant_id", tenantId).eq("file_id", fileId).eq("biz_type", bizType)
                .eq("biz_id", bizId).eq("usage_type", usageType));
        return count != null && count > 0;
    }

    @Override
    public void insertBinding(long tenantId, long fileId, String bizType, String bizId, String usageType,
                              long createdBy, Instant createTime) {
        FileBindingPo binding = new FileBindingPo();
        binding.setTenantId(tenantId);
        binding.setFileId(fileId);
        binding.setBizType(bizType);
        binding.setBizId(bizId);
        binding.setUsageType(usageType);
        binding.setCreatedBy(createdBy);
        binding.setCreateTime(createTime);
        fileBindingMapper.insert(binding);
    }

    @Override
    public void deleteBinding(long tenantId, long fileId, String bizType, String bizId, String usageType) {
        QueryWrapper<FileBindingPo> query = new QueryWrapper<>();
        query.eq("tenant_id", tenantId).eq("file_id", fileId).eq("biz_type", bizType)
                .eq("biz_id", bizId).eq("usage_type", usageType);
        fileBindingMapper.delete(query);
    }

    @Override
    public void deleteBindingsByBiz(long tenantId, String bizType, String bizId) {
        QueryWrapper<FileBindingPo> query = new QueryWrapper<>();
        query.eq("tenant_id", tenantId).eq("biz_type", bizType).eq("biz_id", bizId);
        fileBindingMapper.delete(query);
    }

    @Override
    public List<FileBindingDto> listBindings(long tenantId, String type, String businessId, String usage) {
        QueryWrapper<FileBindingPo> query = new QueryWrapper<>();
        query.eq("tenant_id", tenantId);
        if (type != null) {
            query.eq("biz_type", type);
        }
        if (businessId != null) {
            query.eq("biz_id", businessId);
        }
        if (usage != null) {
            query.eq("usage_type", usage);
        }
        query.orderByAsc("create_time").orderByAsc("id");
        List<FileBindingPo> bindings = fileBindingMapper.selectList(query);
        if (bindings.isEmpty()) {
            return List.of();
        }
        Set<Long> fileIds = new LinkedHashSet<>();
        for (FileBindingPo binding : bindings) {
            if (binding.getFileId() != null) {
                fileIds.add(binding.getFileId());
            }
        }
        if (fileIds.isEmpty()) {
            return List.of();
        }
        return toBindingDtos(tenantId, bindings, fileIds);
    }

    @Override
    public List<FileObjectData> selectExpiredInit(long tenantId, Instant now, int batchSize) {
        QueryWrapper<FileObjectPo> query = new QueryWrapper<>();
        query.eq("tenant_id", tenantId).eq("status", "INIT")
                .lt("expire_at", now).orderByAsc("id").last("LIMIT " + batchSize);
        return toObjectDataList(fileObjectMapper.selectList(query));
    }

    @Override
    public List<FileObjectData> selectStaleRejected(long tenantId, Instant threshold, int batchSize) {
        QueryWrapper<FileObjectPo> query = new QueryWrapper<>();
        query.eq("tenant_id", tenantId).eq("status", "REJECTED")
                .lt("update_time", threshold).orderByAsc("id").last("LIMIT " + batchSize);
        return toObjectDataList(fileObjectMapper.selectList(query));
    }

    @Override
    public List<FileObjectData> selectDeletedWithoutObject(long tenantId, Instant threshold, int batchSize) {
        QueryWrapper<FileObjectPo> query = new QueryWrapper<>();
        query.eq("tenant_id", tenantId).eq("status", "DELETED")
                .lt("deleted_at", threshold).isNull("object_deleted_at")
                .orderByAsc("id").last("LIMIT " + batchSize);
        return toObjectDataList(fileObjectMapper.selectList(query));
    }

    @Override
    public int markDeleted(long tenantId, long fileId, Instant now, String reason, String expectedStatus,
                           Instant rejectedBefore) {
        UpdateWrapper<FileObjectPo> update = new UpdateWrapper<>();
        update.eq("tenant_id", tenantId).eq("id", fileId).eq("status", expectedStatus);
        if (rejectedBefore != null) {
            update.lt("update_time", rejectedBefore);
        }
        update.set("status", "DELETED")
                .set("deleted_at", now)
                .set("delete_reason", reason)
                .set("update_time", now)
                .setSql("expire_at = NULL, version = version + 1");
        return fileObjectMapper.update(null, update);
    }

    @Override
    public int markRejected(long tenantId, long fileId, Instant now) {
        UpdateWrapper<FileObjectPo> update = new UpdateWrapper<>();
        update.eq("tenant_id", tenantId).eq("id", fileId).eq("status", "INIT");
        update.set("status", "REJECTED").set("update_time", now).setSql("version = version + 1");
        return fileObjectMapper.update(null, update);
    }

    @Override
    public int markObjectDeleted(long tenantId, long fileId, Instant now) {
        UpdateWrapper<FileObjectPo> update = new UpdateWrapper<>();
        update.eq("tenant_id", tenantId).eq("id", fileId).isNull("object_deleted_at");
        update.set("object_deleted_at", now).set("update_time", now).setSql("version = version + 1");
        return fileObjectMapper.update(null, update);
    }

    /**
     * 按文件 ID 集合查询文件并组装绑定视图。
     */
    private List<FileBindingDto> toBindingDtos(long tenantId, List<FileBindingPo> bindings, Collection<Long> fileIds) {
        List<FileObjectPo> files = fileObjectMapper.selectList(new QueryWrapper<FileObjectPo>()
                .eq("tenant_id", tenantId).in("id", fileIds));
        Map<Long, FileObjectPo> fileById = new HashMap<>();
        for (FileObjectPo file : files) {
            fileById.put(file.getId(), file);
        }
        List<FileBindingDto> result = new ArrayList<>(bindings.size());
        for (FileBindingPo binding : bindings) {
            FileObjectPo file = fileById.get(binding.getFileId());
            if (file == null) {
                // 外键保证存在；缺失时跳过，避免返回不完整视图
                continue;
            }
            result.add(new FileBindingDto(binding.getFileId(), file.getOriginalName(), file.getExtension(),
                    file.getContentType(), file.getSizeBytes(), binding.getUsageType(), file.getStatus(),
                    binding.getCreateTime()));
        }
        return result;
    }

    /**
     * 文件对象 PO 转应用层数据。
     */
    private static FileObjectData toObjectData(FileObjectPo po) {
        if (po == null) {
            return null;
        }
        FileObjectData data = new FileObjectData();
        data.id = po.id;
        data.tenantId = po.tenantId;
        data.storageProvider = po.storageProvider;
        data.storageBucket = po.storageBucket;
        data.objectKey = po.objectKey;
        data.originalName = po.originalName;
        data.extension = po.extension;
        data.contentType = po.contentType;
        data.sizeBytes = po.sizeBytes;
        data.sha256 = po.sha256;
        data.status = po.status;
        data.uploaderId = po.uploaderId;
        data.expireAt = po.expireAt;
        data.availableAt = po.availableAt;
        data.deletedAt = po.deletedAt;
        data.deleteReason = po.deleteReason;
        data.objectDeletedAt = po.objectDeletedAt;
        data.createTime = po.createTime;
        data.updateTime = po.updateTime;
        data.version = po.version;
        return data;
    }

    /**
     * 文件对象数据转 PO。
     */
    private static FileObjectPo toObjectPo(FileObjectData data) {
        FileObjectPo po = new FileObjectPo();
        po.id = data.id;
        po.tenantId = data.tenantId;
        po.storageProvider = data.storageProvider;
        po.storageBucket = data.storageBucket;
        po.objectKey = data.objectKey;
        po.originalName = data.originalName;
        po.extension = data.extension;
        po.contentType = data.contentType;
        po.sizeBytes = data.sizeBytes;
        po.sha256 = data.sha256;
        po.status = data.status;
        po.uploaderId = data.uploaderId;
        po.expireAt = data.expireAt;
        po.availableAt = data.availableAt;
        po.deletedAt = data.deletedAt;
        po.deleteReason = data.deleteReason;
        po.objectDeletedAt = data.objectDeletedAt;
        po.createTime = data.createTime;
        po.updateTime = data.updateTime;
        po.version = data.version;
        return po;
    }

    /**
     * 文件对象 PO 列表转应用层数据列表。
     */
    private static List<FileObjectData> toObjectDataList(List<FileObjectPo> list) {
        List<FileObjectData> result = new ArrayList<>(list.size());
        for (FileObjectPo po : list) {
            result.add(toObjectData(po));
        }
        return result;
    }
}
