package com.snail.erp.common.application.file;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.snail.erp.common.api.error.CommonErrorCode;
import com.snail.erp.common.api.file.DownloadDisposition;
import com.snail.erp.common.api.file.FileBindCommand;
import com.snail.erp.common.api.file.FileBindingDto;
import com.snail.erp.common.api.file.FileObjectDto;
import com.snail.erp.common.api.file.FileUnbindCommand;
import com.snail.erp.common.api.file.InitUploadRequest;
import com.snail.erp.common.api.file.InitUploadResponse;
import com.snail.erp.common.api.file.PresignedDownload;
import com.snail.erp.common.api.file.PresignedDownloadResponse;
import com.snail.erp.common.config.CommonContext;
import com.snail.erp.common.config.CommonPersistence;
import com.snail.erp.common.config.CommonProperties;
import com.snail.erp.common.config.CommonTransactions;
import com.snail.erp.common.infrastructure.file.verify.MagicTypeDetector;
import com.snail.erp.common.infrastructure.persistence.mapper.file.FileBindingMapper;
import com.snail.erp.common.infrastructure.persistence.mapper.file.FileObjectMapper;
import com.snail.erp.common.infrastructure.persistence.po.file.FileBindingPo;
import com.snail.erp.common.infrastructure.persistence.po.file.FileObjectPo;
import com.snail.platform.framework.core.error.BizException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 文件应用服务：上传会话、完成确认、元数据查询、预签名下载、软删除、绑定维护与清理。
 * 存储调用（HEAD/读取/删除）不放在数据库事务内，失败时再以独立事务落 REJECTED。
 */
@Service
public class FileApplicationService {

    /** 日志仅输出文件 ID 与异常类型，不输出对象 Key、URL、文件名与密钥。 */
    private static final Logger log = LoggerFactory.getLogger(FileApplicationService.class);

    /** 默认绑定用途。 */
    private static final String DEFAULT_USAGE_TYPE = "ATTACHMENT";
    /** 业务类型/业务 ID 最大长度。 */
    private static final int MAX_BIZ_LENGTH = 64;
    /** 用途编码最大长度。 */
    private static final int MAX_USAGE_LENGTH = 32;
    /** 原始文件名最大长度。 */
    private static final int MAX_NAME_LENGTH = 255;
    /** 魔数校验读取前缀字节数。 */
    private static final int MAGIC_PREFIX_BYTES = 32;
    /** 可接受的通用二进制类型，HEAD 返回这些类型时沿用声明类型。 */
    private static final Set<String> GENERIC_CONTENT_TYPES = Set.of("application/octet-stream", "binary/octet-stream");
    /** 删除原因：用户删除。 */
    private static final String REASON_USER_DELETE = "USER_DELETE";
    /** 删除原因：管理员删除。 */
    private static final String REASON_ADMIN_DELETE = "ADMIN_DELETE";
    /** 删除原因：上传会话过期。 */
    private static final String REASON_UPLOAD_EXPIRED = "UPLOAD_EXPIRED";
    /** 删除原因：内容校验驳回后清理（与生产 DDL 注释取值一致）。 */
    private static final String REASON_REJECTED = "VERIFY_FAILED";
    /** 对象 Key 日期段格式（UTC）。 */
    private static final DateTimeFormatter DATE_PATH = DateTimeFormatter.ofPattern("yyyy/MM/dd").withZone(ZoneOffset.UTC);

    /** 上下文（租户、操作人、时钟）。 */
    private final CommonContext context;
    /** 持久化入口。 */
    private final CommonPersistence persistence;
    /** 事务执行入口。 */
    private final CommonTransactions transactions;
    /** 对象存储端口，未启用存储时为不可用占位实现。 */
    private final ObjectStoragePort storage;
    /** common 配置。 */
    private final CommonProperties properties;

    /**
     * 构造文件应用服务。
     *
     * @param context 上下文
     * @param persistence 持久化入口
     * @param transactions 事务入口
     * @param storage 对象存储端口
     * @param properties common 配置
     */
    public FileApplicationService(CommonContext context, CommonPersistence persistence, CommonTransactions transactions,
                                  ObjectStoragePort storage, CommonProperties properties) {
        this.context = context;
        this.persistence = persistence;
        this.transactions = transactions;
        this.storage = storage;
        this.properties = properties;
    }

    /** @return 文件对象 Mapper */
    private FileObjectMapper fileObjectMapper() {
        return persistence.mapper(FileObjectMapper.class);
    }

    /** @return 文件绑定 Mapper */
    private FileBindingMapper fileBindingMapper() {
        return persistence.mapper(FileBindingMapper.class);
    }

    /**
     * 初始化上传会话：校验请求、生成对象 Key 与预签名 PUT 地址，落 INIT 记录。
     *
     * @param request 初始化请求
     * @return 上传会话视图
     */
    public InitUploadResponse initUpload(InitUploadRequest request) {
        if (request == null) {
            throw validation();
        }
        long tenantId = context.requireTenantId();
        long actorId = context.actorId();
        CommonProperties.File fileProps = properties.getFile();
        String originalName = validateOriginalName(request.originalName());
        String extension = MagicTypeDetector.normalizeExtension(originalName);
        if (extension == null || !MagicTypeDetector.isExtensionAllowed(extension, fileProps.getAllowedExtensions())) {
            throw new BizException(CommonErrorCode.COMMON_FILE_TYPE_NOT_ALLOWED);
        }
        String rawContentType = request.contentType();
        if (rawContentType == null || rawContentType.isBlank()) {
            throw validation();
        }
        String contentType = MagicTypeDetector.normalizeContentType(rawContentType);
        if (contentType == null || contentType.isBlank()
                || !MagicTypeDetector.isContentTypeAllowed(extension, contentType)) {
            throw new BizException(CommonErrorCode.COMMON_FILE_TYPE_NOT_ALLOWED);
        }
        Long declaredSize = request.sizeBytes();
        if (declaredSize == null || declaredSize <= 0) {
            throw validation();
        }
        if (declaredSize > fileProps.getMaxSizeBytes()) {
            throw new BizException(CommonErrorCode.COMMON_FILE_TOO_LARGE);
        }
        String declaredSha256 = normalizeSha256(request.sha256());
        Instant now = context.now();
        Duration uploadTtl = fileProps.getUploadUrlTtl();
        Instant uploadExpiresAt = now.plus(uploadTtl);
        String objectKey = buildObjectKey(tenantId, now, extension);
        // 未启用存储时此处抛出 COMMON_FILE_STORAGE_UNAVAILABLE，不产生 INIT 记录
        String bucket = storage.bucket();
        String uploadUrl = storage.presignPut(objectKey, contentType, fileProps.getMaxSizeBytes(), uploadTtl);
        Instant initExpireAt = now.plus(fileProps.getInitExpire());
        FileObjectPo po = new FileObjectPo();
        po.setTenantId(tenantId);
        po.setStorageProvider("S3");
        po.setStorageBucket(bucket);
        po.setObjectKey(objectKey);
        po.setOriginalName(originalName);
        po.setExtension(extension);
        po.setContentType(contentType);
        po.setSizeBytes(declaredSize);
        po.setSha256(declaredSha256);
        po.setStatus(FileStatus.INIT);
        po.setUploaderId(actorId);
        po.setExpireAt(initExpireAt);
        po.setCreateTime(now);
        po.setUpdateTime(now);
        po.setVersion(0);
        transactions.execute(() -> {
            fileObjectMapper().insert(po);
            return null;
        });
        return new InitUploadResponse(po.getId(), uploadUrl, uploadExpiresAt, originalName);
    }

    /**
     * 完成上传确认：仅上传人可操作；事务外校验对象存在性、实际大小、类型、魔数与图片可解码性，
     * 校验失败落 REJECTED 后抛出业务异常；成功置 AVAILABLE；AVAILABLE 重复确认幂等。
     *
     * @param fileId 文件 ID
     * @return 文件元数据
     */
    public FileObjectDto completeUpload(Long fileId) {
        return completeUpload(fileId, null);
    }

    /**
     * 完成上传确认；可选接收客户端声明的 SHA-256 摘要并登记，不作为内容校验或去重依据。
     *
     * @param fileId 文件 ID
     * @param declaredSha256 可选客户端声明的 SHA-256 十六进制摘要
     * @return 文件元数据
     */
    public FileObjectDto completeUpload(Long fileId, String declaredSha256) {
        long id = requireFileId(fileId);
        String normalizedSha256 = normalizeSha256(declaredSha256);
        long tenantId = context.requireTenantId();
        long actorId = context.actorId();
        FileObjectPo file = fileObjectMapper().selectByIdAndTenant(tenantId, id);
        if (file == null) {
            throw notFound();
        }
        if (!Objects.equals(file.getUploaderId(), actorId)) {
            throw new BizException(CommonErrorCode.COMMON_FILE_FORBIDDEN);
        }
        if (FileStatus.AVAILABLE.equals(file.getStatus())) {
            return toObjectDto(file);
        }
        if (!FileStatus.INIT.equals(file.getStatus())) {
            throw stateConflict();
        }
        Instant now = context.now();
        if (file.getExpireAt() != null && !file.getExpireAt().isAfter(now)) {
            // 过期的 INIT 会话不可再完成，按上传过期清理为 DELETED
            markExpiredInit(tenantId, id, now);
            throw stateConflict();
        }
        CommonProperties.File fileProps = properties.getFile();
        String extension = file.getExtension();
        String key = file.getObjectKey();
        // 存储调用均在数据库事务外执行；存储不可用时保持 INIT 并向上抛出
        ObjectHead head;
        try {
            head = storage.head(key);
        } catch (ObjectMissingException ex) {
            head = null;
        }
        if (head == null) {
            rejectAndThrow(tenantId, id, now, CommonErrorCode.COMMON_FILE_CONTENT_MISMATCH);
        }
        long actualSize = head.contentLength();
        if (actualSize > fileProps.getMaxSizeBytes()) {
            rejectAndThrow(tenantId, id, now, CommonErrorCode.COMMON_FILE_TOO_LARGE);
        }
        if (actualSize <= 0) {
            rejectAndThrow(tenantId, id, now, CommonErrorCode.COMMON_FILE_CONTENT_MISMATCH);
        }
        String normalizedHeadType = head.contentType() == null
                ? null : MagicTypeDetector.normalizeContentType(head.contentType());
        String headType = normalizedHeadType == null ? "" : normalizedHeadType;
        if (!headType.isBlank() && !GENERIC_CONTENT_TYPES.contains(headType)
                && !MagicTypeDetector.isContentTypeAllowed(extension, headType)) {
            rejectAndThrow(tenantId, id, now, CommonErrorCode.COMMON_FILE_CONTENT_MISMATCH);
        }
        byte[] prefix;
        try {
            prefix = storage.readPrefix(key, MAGIC_PREFIX_BYTES);
        } catch (ObjectMissingException ex) {
            rejectAndThrow(tenantId, id, now, CommonErrorCode.COMMON_FILE_CONTENT_MISMATCH);
            return null;
        }
        if (!MagicTypeDetector.matchesMagic(extension, prefix)) {
            rejectAndThrow(tenantId, id, now, CommonErrorCode.COMMON_FILE_CONTENT_MISMATCH);
        }
        if (MagicTypeDetector.isImage(extension)) {
            byte[] content;
            try {
                content = storage.readBytes(key, fileProps.getMaxSizeBytes());
            } catch (ObjectMissingException ex) {
                rejectAndThrow(tenantId, id, now, CommonErrorCode.COMMON_FILE_CONTENT_MISMATCH);
                return null;
            }
            if (content != null && content.length > fileProps.getMaxSizeBytes()) {
                rejectAndThrow(tenantId, id, now, CommonErrorCode.COMMON_FILE_TOO_LARGE);
            }
            if (content == null || !MagicTypeDetector.isValidImage(extension, content, fileProps.getMaxImagePixels())) {
                rejectAndThrow(tenantId, id, now, CommonErrorCode.COMMON_FILE_CONTENT_MISMATCH);
            }
        }
        // HEAD 返回具体类型时以实际类型为准；否则沿用声明类型
        String actualContentType = (!headType.isBlank() && !GENERIC_CONTENT_TYPES.contains(headType))
                ? headType : file.getContentType();
        long finalActualSize = actualSize;
        return transactions.execute(() -> {
            FileObjectPo locked = fileObjectMapper().selectByIdAndTenantForUpdate(tenantId, id);
            if (locked == null) {
                throw notFound();
            }
            if (!Objects.equals(locked.getUploaderId(), actorId)) {
                throw new BizException(CommonErrorCode.COMMON_FILE_FORBIDDEN);
            }
            if (FileStatus.AVAILABLE.equals(locked.getStatus())) {
                return toObjectDto(locked);
            }
            if (!FileStatus.INIT.equals(locked.getStatus())) {
                throw stateConflict();
            }
            Instant confirmedAt = context.now();
            if (locked.getExpireAt() != null && !locked.getExpireAt().isAfter(confirmedAt)) {
                throw stateConflict();
            }
            int currentVersion = versionOf(locked);
            UpdateWrapper<FileObjectPo> update = new UpdateWrapper<>();
            update.eq("tenant_id", tenantId).eq("id", id)
                    .eq("status", FileStatus.INIT).eq("version", currentVersion);
            update.set("status", FileStatus.AVAILABLE)
                    .set("available_at", confirmedAt)
                    .set("size_bytes", finalActualSize)
                    .set("content_type", actualContentType)
                    .set("update_time", confirmedAt)
                    .set("version", currentVersion + 1)
                    .setSql("expire_at = NULL");
            if (normalizedSha256 != null) {
                update.set("sha256", normalizedSha256);
            }
            if (fileObjectMapper().update(null, update) == 0) {
                throw stateConflict();
            }
            locked.setStatus(FileStatus.AVAILABLE);
            locked.setAvailableAt(confirmedAt);
            locked.setSizeBytes(finalActualSize);
            locked.setContentType(actualContentType);
            if (normalizedSha256 != null) {
                locked.setSha256(normalizedSha256);
            }
            locked.setExpireAt(null);
            locked.setUpdateTime(confirmedAt);
            locked.setVersion(currentVersion + 1);
            return toObjectDto(locked);
        });
    }

    /**
     * 校验并归一化可选客户端 SHA-256 声明；空值原样返回，格式非法按参数校验失败处理。
     *
     * @param sha256 原始声明值
     * @return 小写 64 位十六进制摘要或 null
     */
    private String normalizeSha256(String sha256) {
        if (sha256 == null) {
            return null;
        }
        if (!sha256.matches("^[a-fA-F0-9]{64}$")) {
            throw validation();
        }
        return sha256.toLowerCase(Locale.ROOT);
    }

    /**
     * 查询文件元数据（租户隔离，不存在抛 NOT_FOUND）。
     *
     * @param fileId 文件 ID
     * @return 文件元数据
     */
    public FileObjectDto getFile(Long fileId) {
        long id = requireFileId(fileId);
        long tenantId = context.requireTenantId();
        FileObjectPo file = fileObjectMapper().selectByIdAndTenant(tenantId, id);
        if (file == null) {
            throw notFound();
        }
        return toObjectDto(file);
    }

    /**
     * 生成下载预签名地址（仅 AVAILABLE），控制器用视图。
     *
     * @param fileId 文件 ID
     * @param disposition 响应头策略，空时默认 attachment
     * @return 下载地址视图
     */
    public PresignedDownloadResponse downloadUrl(Long fileId, DownloadDisposition disposition) {
        PresignedDownload download = presignedDownload(fileId, disposition);
        return new PresignedDownloadResponse(fileId, download.url(), download.expiresAt(), download.disposition());
    }

    /**
     * 生成下载预签名地址（仅 AVAILABLE）。
     *
     * @param fileId 文件 ID
     * @param disposition 响应头策略，空时默认 attachment
     * @return 下载地址
     */
    public PresignedDownload presignedDownload(Long fileId, DownloadDisposition disposition) {
        long id = requireFileId(fileId);
        long tenantId = context.requireTenantId();
        FileObjectPo file = fileObjectMapper().selectByIdAndTenant(tenantId, id);
        if (file == null) {
            throw notFound();
        }
        if (!FileStatus.AVAILABLE.equals(file.getStatus())) {
            throw stateConflict();
        }
        DownloadDisposition actualDisposition = disposition == null ? DownloadDisposition.ATTACHMENT : disposition;
        Duration ttl = properties.getFile().getDownloadUrlTtl();
        String url = storage.presignGet(file.getObjectKey(), file.getOriginalName(), actualDisposition, ttl);
        Instant expiresAt = context.now().plus(ttl);
        return new PresignedDownload(url, expiresAt, actualDisposition);
    }

    /**
     * 软删除文件：仅上传人或具备管理权限（common:file:delete）的调用方可操作；存在任一绑定拒绝；
     * INIT/AVAILABLE 置 DELETED，DELETED 重复删除幂等；物理对象由清理任务删除。
     *
     * @param fileId 文件 ID
     * @return 删除后的文件元数据
     */
    public FileObjectDto deleteFile(Long fileId) {
        long id = requireFileId(fileId);
        long tenantId = context.requireTenantId();
        long actorId = context.actorId();
        boolean admin = hasAdminPermission();
        return transactions.execute(() -> {
            FileObjectPo locked = fileObjectMapper().selectByIdAndTenantForUpdate(tenantId, id);
            if (locked == null) {
                throw notFound();
            }
            boolean uploader = Objects.equals(locked.getUploaderId(), actorId);
            if (!uploader && !admin) {
                throw new BizException(CommonErrorCode.COMMON_FILE_FORBIDDEN);
            }
            if (FileStatus.DELETED.equals(locked.getStatus())) {
                return toObjectDto(locked);
            }
            Long bound = fileBindingMapper().selectCount(new QueryWrapper<FileBindingPo>()
                    .eq("tenant_id", tenantId).eq("file_id", id));
            if (bound != null && bound > 0) {
                throw new BizException(CommonErrorCode.COMMON_FILE_BOUND);
            }
            if (!FileStatus.INIT.equals(locked.getStatus()) && !FileStatus.AVAILABLE.equals(locked.getStatus())) {
                // REJECTED 已不可用，不允许再次删除
                throw stateConflict();
            }
            Instant now = context.now();
            String reason = uploader ? REASON_USER_DELETE : REASON_ADMIN_DELETE;
            int currentVersion = versionOf(locked);
            UpdateWrapper<FileObjectPo> update = new UpdateWrapper<>();
            update.eq("tenant_id", tenantId).eq("id", id)
                    .eq("status", locked.getStatus()).eq("version", currentVersion);
            update.set("status", FileStatus.DELETED)
                    .set("deleted_at", now)
                    .set("delete_reason", reason)
                    .set("update_time", now)
                    .set("version", currentVersion + 1)
                    .setSql("expire_at = NULL");
            if (fileObjectMapper().update(null, update) == 0) {
                throw stateConflict();
            }
            locked.setStatus(FileStatus.DELETED);
            locked.setDeletedAt(now);
            locked.setDeleteReason(reason);
            locked.setUpdateTime(now);
            locked.setExpireAt(null);
            locked.setVersion(currentVersion + 1);
            return toObjectDto(locked);
        });
    }

    /**
     * 查询当前租户的绑定列表，bizType、bizId、usageType 均可选（空表示不过滤）。
     *
     * @param bizType 业务类型
     * @param bizId 业务对象 ID
     * @param usageType 用途编码
     * @return 绑定文件列表（按绑定时间升序）
     */
    public List<FileBindingDto> listBindings(String bizType, String bizId, String usageType) {
        long tenantId = context.requireTenantId();
        String type = trimToNull(bizType);
        String businessId = trimToNull(bizId);
        String usage = trimToNull(usageType);
        if (type != null && type.length() > MAX_BIZ_LENGTH) {
            throw validation();
        }
        if (businessId != null && businessId.length() > MAX_BIZ_LENGTH) {
            throw validation();
        }
        if (usage != null && usage.length() > MAX_USAGE_LENGTH) {
            throw validation();
        }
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
        List<FileBindingPo> bindings = fileBindingMapper().selectList(query);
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
        List<FileObjectPo> files = fileObjectMapper().selectList(new QueryWrapper<FileObjectPo>()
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
     * 按业务对象查询全部绑定文件（跨模块 Facade 用，bizType 与 bizId 必填）。
     *
     * @param bizType 业务类型
     * @param bizId 业务对象 ID
     * @return 绑定文件列表
     */
    public List<FileBindingDto> listByBiz(String bizType, String bizId) {
        String type = requireText(bizType, MAX_BIZ_LENGTH);
        String businessId = requireText(bizId, MAX_BIZ_LENGTH);
        return listBindings(type, businessId, null);
    }

    /**
     * 将 AVAILABLE 文件绑定到业务对象；相同绑定幂等；并发唯一键冲突时再次确认已存在即视为成功。
     *
     * @param command 绑定命令
     */
    public void bind(FileBindCommand command) {
        if (command == null) {
            throw validation();
        }
        long fileId = requireFileId(command.fileId());
        String bizType = requireText(command.bizType(), MAX_BIZ_LENGTH);
        String bizId = requireText(command.bizId(), MAX_BIZ_LENGTH);
        String usageType = resolveUsageType(command.usageType());
        long tenantId = context.requireTenantId();
        long actorId = context.actorId();
        try {
            transactions.execute(() -> {
                // 锁定文件行，防止与删除/并发绑定交错
                FileObjectPo file = fileObjectMapper().selectByIdAndTenantForUpdate(tenantId, fileId);
                if (file == null) {
                    throw notFound();
                }
                if (!FileStatus.AVAILABLE.equals(file.getStatus())) {
                    throw stateConflict();
                }
                if (bindingExists(tenantId, fileId, bizType, bizId, usageType)) {
                    return null;
                }
                FileBindingPo binding = new FileBindingPo();
                binding.setTenantId(tenantId);
                binding.setFileId(fileId);
                binding.setBizType(bizType);
                binding.setBizId(bizId);
                binding.setUsageType(usageType);
                binding.setCreatedBy(actorId);
                binding.setCreateTime(context.now());
                fileBindingMapper().insert(binding);
                return null;
            });
        } catch (RuntimeException ex) {
            // 唯一键冲突或行锁竞争后若绑定已存在，则幂等返回；其余异常原样抛出
            if (bindingExists(tenantId, fileId, bizType, bizId, usageType)) {
                return;
            }
            throw ex;
        }
    }

    /**
     * 精确解除一条绑定；绑定不存在时幂等返回。
     *
     * @param command 解绑命令
     */
    public void unbind(FileUnbindCommand command) {
        if (command == null) {
            throw validation();
        }
        long fileId = requireFileId(command.fileId());
        String bizType = requireText(command.bizType(), MAX_BIZ_LENGTH);
        String bizId = requireText(command.bizId(), MAX_BIZ_LENGTH);
        String usageType = resolveUsageType(command.usageType());
        long tenantId = context.requireTenantId();
        transactions.execute(() -> {
            QueryWrapper<FileBindingPo> query = new QueryWrapper<>();
            query.eq("tenant_id", tenantId).eq("file_id", fileId).eq("biz_type", bizType)
                    .eq("biz_id", bizId).eq("usage_type", usageType);
            fileBindingMapper().delete(query);
            return null;
        });
    }

    /**
     * 解除某业务对象下的全部绑定；绑定不存在时幂等返回。
     *
     * @param bizType 业务类型
     * @param bizId 业务对象 ID
     */
    public void unbindByBiz(String bizType, String bizId) {
        String type = requireText(bizType, MAX_BIZ_LENGTH);
        String businessId = requireText(bizId, MAX_BIZ_LENGTH);
        long tenantId = context.requireTenantId();
        transactions.execute(() -> {
            QueryWrapper<FileBindingPo> query = new QueryWrapper<>();
            query.eq("tenant_id", tenantId).eq("biz_type", type).eq("biz_id", businessId);
            fileBindingMapper().delete(query);
            return null;
        });
    }

    /**
     * 清理当前租户的过期上传会话、驳回后超期记录与已删除对象（基础实现，供定时任务/测试调用）。
     *
     * @return 本轮处理的记录数
     */
    public int cleanup() {
        return cleanup(context.requireTenantId());
    }

    /**
     * 清理指定租户的文件记录与对象，每类最多处理 cleanupBatchSize 条；单个存储异常跳过不中断。
     *
     * @param tenantId 租户 ID
     * @return 本轮处理的记录数
     */
    public int cleanup(long tenantId) {
        CommonProperties.File fileProps = properties.getFile();
        int batchSize = Math.max(1, fileProps.getCleanupBatchSize());
        Instant now = context.now();
        int processed = 0;
        processed += expireStaleInit(tenantId, now, batchSize);
        processed += purgeStaleRejected(tenantId, now, fileProps.getDeleteGrace(), batchSize);
        processed += purgeDeletedObjects(tenantId, now, fileProps.getDeleteGrace(), batchSize);
        return processed;
    }

    /**
     * 过期 INIT 置 DELETED（原因 UPLOAD_EXPIRED）。
     *
     * @param tenantId 租户 ID
     * @param now 当前时间
     * @param batchSize 批量上限
     * @return 处理条数
     */
    private int expireStaleInit(long tenantId, Instant now, int batchSize) {
        QueryWrapper<FileObjectPo> query = new QueryWrapper<>();
        query.eq("tenant_id", tenantId).eq("status", FileStatus.INIT)
                .lt("expire_at", now).orderByAsc("id").last("LIMIT " + batchSize);
        List<FileObjectPo> rows = fileObjectMapper().selectList(query);
        int processed = 0;
        for (FileObjectPo row : rows) {
            Integer updated = transactions.execute(() -> markDeleted(tenantId, row.getId(), now,
                    REASON_UPLOAD_EXPIRED, FileStatus.INIT, null));
            if (updated != null && updated > 0) {
                processed++;
            }
        }
        return processed;
    }

    /**
     * REJECTED 超过 deleteGrace 的记录置 DELETED（以 update_time 作为驳回时间）。
     *
     * @param tenantId 租户 ID
     * @param now 当前时间
     * @param deleteGrace 删除宽限期
     * @param batchSize 批量上限
     * @return 处理条数
     */
    private int purgeStaleRejected(long tenantId, Instant now, Duration deleteGrace, int batchSize) {
        Instant threshold = now.minus(deleteGrace);
        QueryWrapper<FileObjectPo> query = new QueryWrapper<>();
        query.eq("tenant_id", tenantId).eq("status", FileStatus.REJECTED)
                .lt("update_time", threshold).orderByAsc("id").last("LIMIT " + batchSize);
        List<FileObjectPo> rows = fileObjectMapper().selectList(query);
        int processed = 0;
        for (FileObjectPo row : rows) {
            Integer updated = transactions.execute(() -> markDeleted(tenantId, row.getId(), now,
                    REASON_REJECTED, FileStatus.REJECTED, threshold));
            if (updated != null && updated > 0) {
                processed++;
            }
        }
        return processed;
    }

    /**
     * 已删除超过 deleteGrace 且无绑定的记录：先物理删除对象，成功后写 object_deleted_at；
     * 存储异常仅记录文件 ID 并跳过。
     *
     * @param tenantId 租户 ID
     * @param now 当前时间
     * @param deleteGrace 删除宽限期
     * @param batchSize 批量上限
     * @return 处理条数
     */
    private int purgeDeletedObjects(long tenantId, Instant now, Duration deleteGrace, int batchSize) {
        Instant threshold = now.minus(deleteGrace);
        QueryWrapper<FileObjectPo> query = new QueryWrapper<>();
        query.eq("tenant_id", tenantId).eq("status", FileStatus.DELETED)
                .lt("deleted_at", threshold).isNull("object_deleted_at")
                .orderByAsc("id").last("LIMIT " + batchSize);
        List<FileObjectPo> rows = fileObjectMapper().selectList(query);
        int processed = 0;
        for (FileObjectPo row : rows) {
            try {
                Long bound = fileBindingMapper().selectCount(new QueryWrapper<FileBindingPo>()
                        .eq("tenant_id", tenantId).eq("file_id", row.getId()));
                if (bound != null && bound > 0) {
                    // 理论上 DELETED 文件不存在绑定；存在绑定时保留对象避免误删
                    continue;
                }
                storage.delete(row.getObjectKey());
            } catch (RuntimeException ex) {
                log.warn("文件对象物理删除失败 fileId={} exception={}", row.getId(), ex.getClass().getSimpleName());
                continue;
            }
            Integer updated = transactions.execute(() -> {
                UpdateWrapper<FileObjectPo> update = new UpdateWrapper<>();
                update.eq("tenant_id", tenantId).eq("id", row.getId()).isNull("object_deleted_at");
                update.set("object_deleted_at", now).set("update_time", now).setSql("version = version + 1");
                return fileObjectMapper().update(null, update);
            });
            if (updated != null && updated > 0) {
                processed++;
            }
        }
        return processed;
    }

    /**
     * 条件更新：将指定状态的记录置 DELETED 并清空 expire_at。
     *
     * @param tenantId 租户 ID
     * @param fileId 文件 ID
     * @param now 当前时间
     * @param reason 删除原因
     * @param expectedStatus 期望原状态
     * @param rejectedBefore 非空时要求 update_time 早于该时间（仅 REJECTED 清理使用）
     * @return 更新行数
     */
    private int markDeleted(long tenantId, Long fileId, Instant now, String reason, String expectedStatus,
                            Instant rejectedBefore) {
        UpdateWrapper<FileObjectPo> update = new UpdateWrapper<>();
        update.eq("tenant_id", tenantId).eq("id", fileId).eq("status", expectedStatus);
        if (rejectedBefore != null) {
            update.lt("update_time", rejectedBefore);
        }
        update.set("status", FileStatus.DELETED)
                .set("deleted_at", now)
                .set("delete_reason", reason)
                .set("update_time", now)
                .setSql("expire_at = NULL, version = version + 1");
        return fileObjectMapper().update(null, update);
    }

    /**
     * 标记上传会话过期删除（仅 INIT 状态生效）。
     *
     * @param tenantId 租户 ID
     * @param fileId 文件 ID
     * @param now 当前时间
     */
    private void markExpiredInit(long tenantId, Long fileId, Instant now) {
        transactions.execute(() -> markDeleted(tenantId, fileId, now, REASON_UPLOAD_EXPIRED, FileStatus.INIT, null));
    }

    /**
     * 校验失败：独立事务置 REJECTED 后抛出业务异常。
     *
     * @param tenantId 租户 ID
     * @param fileId 文件 ID
     * @param now 当前时间
     * @param errorCode 失败错误码
     */
    private void rejectAndThrow(long tenantId, Long fileId, Instant now, CommonErrorCode errorCode) {
        markRejected(tenantId, fileId, now);
        throw new BizException(errorCode);
    }

    /**
     * 将 INIT 记录置 REJECTED（仅状态仍为 INIT 时生效），不写入 deleted_at。
     *
     * @param tenantId 租户 ID
     * @param fileId 文件 ID
     * @param now 当前时间
     */
    private void markRejected(long tenantId, Long fileId, Instant now) {
        transactions.execute(() -> {
            UpdateWrapper<FileObjectPo> update = new UpdateWrapper<>();
            update.eq("tenant_id", tenantId).eq("id", fileId).eq("status", FileStatus.INIT);
            update.set("status", FileStatus.REJECTED).set("update_time", now).setSql("version = version + 1");
            return fileObjectMapper().update(null, update);
        });
    }

    /**
     * 判断绑定是否已存在（当前租户）。
     *
     * @param tenantId 租户 ID
     * @param fileId 文件 ID
     * @param bizType 业务类型
     * @param bizId 业务对象 ID
     * @param usageType 用途编码
     * @return 是否已存在
     */
    private boolean bindingExists(long tenantId, long fileId, String bizType, String bizId, String usageType) {
        Long count = fileBindingMapper().selectCount(new QueryWrapper<FileBindingPo>()
                .eq("tenant_id", tenantId).eq("file_id", fileId).eq("biz_type", bizType)
                .eq("biz_id", bizId).eq("usage_type", usageType));
        return count != null && count > 0;
    }

    /**
     * 生成对象 Key：{keyPrefix}/{tenantId}/{yyyy}/{MM}/{dd}/{uuid}.{ext}；Key 不对外暴露。
     *
     * @param tenantId 租户 ID
     * @param now 当前时间（UTC 日期段）
     * @param extension 规范扩展名
     * @return 对象 Key
     */
    private String buildObjectKey(long tenantId, Instant now, String extension) {
        String prefix = properties.getFile().getStorage().getKeyPrefix();
        String normalizedPrefix = prefix == null ? "" : prefix.trim().replaceAll("^/+", "").replaceAll("/+$", "");
        if (normalizedPrefix.isEmpty()) {
            normalizedPrefix = "common";
        }
        String uuid = UUID.randomUUID().toString().replace("-", "");
        return normalizedPrefix + "/" + tenantId + "/" + DATE_PATH.format(now) + "/" + uuid + "." + extension;
    }

    /**
     * 校验原始文件名：非空、长度不超过 255、禁止路径分隔符与控制字符。
     *
     * @param originalName 原始文件名
     * @return 原样返回的合法文件名
     */
    private String validateOriginalName(String originalName) {
        if (originalName == null || originalName.isBlank() || originalName.length() > MAX_NAME_LENGTH) {
            throw validation();
        }
        for (int i = 0; i < originalName.length(); i++) {
            char c = originalName.charAt(i);
            if (c < 0x20 || c == 0x7f || c == '/' || c == '\\') {
                throw validation();
            }
        }
        return originalName;
    }

    /**
     * 校验并规范化必填字符串（去首尾空白、限制长度）。
     *
     * @param value 原始值
     * @param maxLength 最大长度
     * @return 去空白后的值
     */
    private String requireText(String value, int maxLength) {
        String trimmed = trimToNull(value);
        if (trimmed == null || trimmed.length() > maxLength) {
            throw validation();
        }
        return trimmed;
    }

    /**
     * 去除首尾空白，空串转为 null。
     *
     * @param value 原始值
     * @return 规范化值或 null
     */
    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /**
     * 解析用途编码：空时默认 ATTACHMENT，超长拒绝。
     *
     * @param usageType 原始用途编码
     * @return 规范化用途编码
     */
    private String resolveUsageType(String usageType) {
        String usage = trimToNull(usageType);
        if (usage == null) {
            return DEFAULT_USAGE_TYPE;
        }
        if (usage.length() > MAX_USAGE_LENGTH) {
            throw validation();
        }
        return usage;
    }

    /**
     * 校验文件 ID 为正数。
     *
     * @param fileId 文件 ID
     * @return 文件 ID
     */
    private long requireFileId(Long fileId) {
        if (fileId == null || fileId <= 0) {
            throw validation();
        }
        return fileId;
    }

    /**
     * 当前操作人是否具备管理删除权限。
     *
     * @return 是否具备 common:file:delete
     */
    private boolean hasAdminPermission() {
        return context.currentPrincipal()
                .map(principal -> principal.permissions() != null
                        && principal.permissions().contains("common:file:delete"))
                .orElse(false);
    }

    /** @return 文件元数据视图 */
    private static FileObjectDto toObjectDto(FileObjectPo file) {
        return new FileObjectDto(file.getId(), file.getOriginalName(), file.getExtension(), file.getContentType(),
                file.getSizeBytes(), file.getStatus(), file.getAvailableAt(), file.getUploaderId(),
                file.getCreateTime());
    }

    /** @return 记录版本号，空按 0 处理 */
    private static int versionOf(FileObjectPo file) {
        return file.getVersion() == null ? 0 : file.getVersion();
    }

    /** @return 校验失败业务异常 */
    private static BizException validation() {
        return new BizException(CommonErrorCode.COMMON_VALIDATION_ERROR);
    }

    /** @return 文件不存在业务异常 */
    private static BizException notFound() {
        return new BizException(CommonErrorCode.COMMON_FILE_NOT_FOUND);
    }

    /** @return 文件状态冲突业务异常 */
    private static BizException stateConflict() {
        return new BizException(CommonErrorCode.COMMON_FILE_STATE_CONFLICT);
    }
}
