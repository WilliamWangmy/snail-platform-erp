package com.snail.erp.common.application.repository;

import com.snail.erp.common.api.file.FileBindingDto;
import com.snail.erp.common.application.file.FileObjectData;
import java.time.Instant;
import java.util.List;

/**
 * 文件对象与业务绑定持久化仓库接口。
 */
public interface FileRepository {

    /**
     * 新增文件对象，并回填主键。
     *
     * @param data 文件对象数据
     */
    void insertObject(FileObjectData data);

    /**
     * 按主键查询文件对象。
     *
     * @param tenantId 租户 ID
     * @param id 文件 ID
     * @return 文件对象数据，不存在时返回 null
     */
    FileObjectData selectByIdAndTenant(long tenantId, long id);

    /**
     * 按主键加锁查询文件对象。
     *
     * @param tenantId 租户 ID
     * @param id 文件 ID
     * @return 文件对象数据，不存在时返回 null
     */
    FileObjectData selectByIdAndTenantForUpdate(long tenantId, long id);

    /**
     * 标记文件对象可用。
     *
     * @param tenantId 租户 ID
     * @param id 文件 ID
     * @param currentVersion 当前版本号
     * @param confirmedAt 确认时间
     * @param sizeBytes 文件大小
     * @param contentType 内容类型
     * @param sha256 文件摘要
     * @return 更新行数
     */
    int markAvailable(long tenantId, long id, int currentVersion, Instant confirmedAt, long sizeBytes, String contentType, String sha256);

    /**
     * 标记文件对象为用户删除。
     *
     * @param tenantId 租户 ID
     * @param id 文件 ID
     * @param currentStatus 当前状态
     * @param currentVersion 当前版本号
     * @param now 当前时间
     * @param reason 删除原因
     * @return 更新行数
     */
    int markUserDeleted(long tenantId, long id, String currentStatus, int currentVersion, Instant now, String reason);

    /**
     * 统计文件绑定数量。
     *
     * @param tenantId 租户 ID
     * @param fileId 文件 ID
     * @return 绑定数量
     */
    long countBindings(long tenantId, long fileId);

    /**
     * 判断绑定是否存在。
     *
     * @param tenantId 租户 ID
     * @param fileId 文件 ID
     * @param bizType 业务类型
     * @param bizId 业务 ID
     * @param usageType 使用类型
     * @return 是否存在
     */
    boolean bindingExists(long tenantId, long fileId, String bizType, String bizId, String usageType);

    /**
     * 新增文件绑定。
     *
     * @param tenantId 租户 ID
     * @param fileId 文件 ID
     * @param bizType 业务类型
     * @param bizId 业务 ID
     * @param usageType 使用类型
     * @param createdBy 创建人
     * @param createTime 创建时间
     */
    void insertBinding(long tenantId, long fileId, String bizType, String bizId, String usageType, long createdBy, Instant createTime);

    /**
     * 删除指定文件绑定。
     *
     * @param tenantId 租户 ID
     * @param fileId 文件 ID
     * @param bizType 业务类型
     * @param bizId 业务 ID
     * @param usageType 使用类型
     */
    void deleteBinding(long tenantId, long fileId, String bizType, String bizId, String usageType);

    /**
     * 按业务删除文件绑定。
     *
     * @param tenantId 租户 ID
     * @param bizType 业务类型
     * @param bizId 业务 ID
     */
    void deleteBindingsByBiz(long tenantId, String bizType, String bizId);

    /**
     * 查询文件绑定列表。
     *
     * @param tenantId 租户 ID
     * @param type 业务类型（可选）
     * @param businessId 业务 ID（可选）
     * @param usage 使用类型（可选）
     * @return 绑定列表
     */
    List<FileBindingDto> listBindings(long tenantId, String type, String businessId, String usage);

    /**
     * 查询过期的初始化文件对象。
     *
     * @param tenantId 租户 ID
     * @param now 当前时间
     * @param batchSize 批量大小
     * @return 文件对象列表
     */
    List<FileObjectData> selectExpiredInit(long tenantId, Instant now, int batchSize);

    /**
     * 查询待清理的驳回文件对象。
     *
     * @param tenantId 租户 ID
     * @param threshold 阈值时间
     * @param batchSize 批量大小
     * @return 文件对象列表
     */
    List<FileObjectData> selectStaleRejected(long tenantId, Instant threshold, int batchSize);

    /**
     * 查询已删除但对象仍存在的文件。
     *
     * @param tenantId 租户 ID
     * @param threshold 阈值时间
     * @param batchSize 批量大小
     * @return 文件对象列表
     */
    List<FileObjectData> selectDeletedWithoutObject(long tenantId, Instant threshold, int batchSize);

    /**
     * 标记文件对象删除。
     *
     * @param tenantId 租户 ID
     * @param fileId 文件 ID
     * @param now 当前时间
     * @param reason 原因
     * @param expectedStatus 期望状态
     * @param rejectedBefore 驳回时间阈值
     * @return 更新行数
     */
    int markDeleted(long tenantId, long fileId, Instant now, String reason, String expectedStatus, Instant rejectedBefore);

    /**
     * 标记文件对象驳回。
     *
     * @param tenantId 租户 ID
     * @param fileId 文件 ID
     * @param now 当前时间
     * @return 更新行数
     */
    int markRejected(long tenantId, long fileId, Instant now);

    /**
     * 标记文件对象存储已删除。
     *
     * @param tenantId 租户 ID
     * @param fileId 文件 ID
     * @param now 当前时间
     * @return 更新行数
     */
    int markObjectDeleted(long tenantId, long fileId, Instant now);
}
