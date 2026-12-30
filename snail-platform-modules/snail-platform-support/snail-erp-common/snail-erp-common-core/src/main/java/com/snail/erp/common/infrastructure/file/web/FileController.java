package com.snail.erp.common.infrastructure.file.web;

import com.snail.erp.common.api.error.CommonErrorCode;
import com.snail.erp.common.api.file.DownloadDisposition;
import com.snail.erp.common.api.file.FileBindingDto;
import com.snail.erp.common.api.file.FileObjectDto;
import com.snail.erp.common.api.file.CompleteUploadRequest;
import com.snail.erp.common.api.file.InitUploadRequest;
import com.snail.erp.common.api.file.InitUploadResponse;
import com.snail.erp.common.api.file.PresignedDownloadResponse;
import com.snail.erp.common.application.file.FileApplicationService;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.framework.web.operationlog.OperationLog;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 文件 REST 接口（详细设计 §7.4）；日志仅记录文件 ID，不记录文件名、对象 Key 与预签名地址。
 */
@RestController
@RequestMapping("/api/v1/common/files")
public class FileController {

    /** 文件应用服务。 */
    private final FileApplicationService fileApplicationService;

    /**
     * 构造文件控制器。
     *
     * @param fileApplicationService 文件应用服务
     */
    public FileController(FileApplicationService fileApplicationService) {
        this.fileApplicationService = fileApplicationService;
    }

    /**
     * 初始化上传会话并返回预签名 PUT 地址。
     *
     * @param request 初始化请求
     * @return 上传会话视图
     */
    @PostMapping("/uploads")
    @RequiresPermission("common:file:upload")
    @OperationLog(module = "common", action = "file:upload-init", targetType = "File",
            targetSpEL = "", mask = {"originalName", "sha256"})
    public ApiResponse<InitUploadResponse> initUpload(@Valid @RequestBody InitUploadRequest request) {
        return ApiResponse.success(fileApplicationService.initUpload(request));
    }

    /**
     * 完成上传确认。
     *
     * @param fileId 文件 ID
     * @param request 可选完成确认请求，可为空
     * @return 文件元数据
     */
    @PostMapping("/{fileId}/complete")
    @RequiresPermission("common:file:upload")
    @OperationLog(module = "common", action = "file:complete", targetType = "File",
            targetSpEL = "#a0", mask = {"sha256"})
    public ApiResponse<FileObjectDto> complete(@PathVariable("fileId") Long fileId,
                                               @Valid @RequestBody(required = false) CompleteUploadRequest request) {
        return ApiResponse.success(fileApplicationService.completeUpload(fileId,
                request == null ? null : request.sha256()));
    }

    /**
     * 查询文件元数据。
     *
     * @param fileId 文件 ID
     * @return 文件元数据
     */
    @GetMapping("/{fileId}")
    @RequiresPermission("common:file:read")
    public ApiResponse<FileObjectDto> get(@PathVariable("fileId") Long fileId) {
        return ApiResponse.success(fileApplicationService.getFile(fileId));
    }

    /**
     * 生成下载预签名地址（仅 AVAILABLE）。
     *
     * @param fileId 文件 ID
     * @param disposition 响应头策略 inline/attachment，缺省 attachment
     * @return 下载地址视图
     */
    @GetMapping("/{fileId}/download-url")
    @RequiresPermission("common:file:read")
    public ApiResponse<PresignedDownloadResponse> downloadUrl(
            @PathVariable("fileId") Long fileId,
            @RequestParam(value = "disposition", required = false) String disposition) {
        return ApiResponse.success(fileApplicationService.downloadUrl(fileId, parseDisposition(disposition)));
    }

    /**
     * 软删除文件（仅上传人或具备管理权限的调用方）。
     *
     * @param fileId 文件 ID
     * @return 删除后的文件元数据
     */
    @DeleteMapping("/{fileId}")
    @RequiresPermission("common:file:delete")
    @OperationLog(module = "common", action = "file:delete", targetType = "File", targetSpEL = "#a0")
    public ApiResponse<FileObjectDto> delete(@PathVariable("fileId") Long fileId) {
        return ApiResponse.success(fileApplicationService.deleteFile(fileId));
    }

    /**
     * 查询文件绑定列表；bizType、bizId、usageType 均可选，仅当前租户。
     *
     * @param bizType 业务类型
     * @param bizId 业务对象 ID
     * @param usageType 用途编码
     * @return 绑定文件列表
     */
    @GetMapping
    @RequiresPermission("common:file:read")
    public ApiResponse<List<FileBindingDto>> list(
            @RequestParam(value = "bizType", required = false) String bizType,
            @RequestParam(value = "bizId", required = false) String bizId,
            @RequestParam(value = "usageType", required = false) String usageType) {
        return ApiResponse.success(fileApplicationService.listBindings(bizType, bizId, usageType));
    }

    /**
     * 解析下载策略参数，非法值按参数校验失败处理。
     *
     * @param disposition 原始参数
     * @return 下载策略
     */
    private DownloadDisposition parseDisposition(String disposition) {
        if (disposition == null || disposition.isBlank()) {
            return DownloadDisposition.ATTACHMENT;
        }
        String normalized = disposition.trim().toLowerCase(java.util.Locale.ROOT);
        if ("inline".equals(normalized)) {
            return DownloadDisposition.INLINE;
        }
        if ("attachment".equals(normalized)) {
            return DownloadDisposition.ATTACHMENT;
        }
        throw new BizException(CommonErrorCode.COMMON_VALIDATION_ERROR);
    }
}
