package com.snail.erp.common.infrastructure.web.notify;

import com.snail.erp.common.api.notify.CreateTemplateRequest;
import com.snail.erp.common.api.notify.CreateTemplateVersionRequest;
import com.snail.erp.common.api.notify.NotifyTemplateDetailDto;
import com.snail.erp.common.api.notify.NotifyTemplateDto;
import com.snail.erp.common.api.notify.PreviewTemplateRequest;
import com.snail.erp.common.api.notify.PreviewTemplateResponse;
import com.snail.erp.common.api.notify.TemplateVersionDto;
import com.snail.erp.common.api.notify.TemplateVersionSummaryDto;
import com.snail.erp.common.api.notify.UpdateTemplateRequest;
import com.snail.erp.common.api.notify.UpdateTemplateVersionRequest;
import com.snail.erp.common.application.notify.NotifyTemplateApplicationService;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.framework.web.operationlog.OperationLog;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 通知模板管理接口（前缀 /api/v1/common/notify/templates）。
 *
 * <p>版本路径参数为逻辑版本号 versionNo，不是版本主键。</p>
 */
@RestController
@RequestMapping("/api/v1/common/notify/templates")
public class NotifyTemplateController {

    /** 模板应用服务。 */
    private final NotifyTemplateApplicationService templateService;

    /**
     * 创建模板控制器。
     *
     * @param templateService 模板应用服务
     */
    public NotifyTemplateController(NotifyTemplateApplicationService templateService) {
        this.templateService = templateService;
    }

    /**
     * 分页查询模板头。
     *
     * @param templateCode 模板编码
     * @param channel 通道
     * @param category 分类
     * @param status 状态
     * @param page 页码
     * @param size 每页数量
     * @return 分页模板头
     */
    @GetMapping
    @RequiresPermission("common:notify-template:read")
    public ApiResponse<PageResult<NotifyTemplateDto>> list(@RequestParam(required = false) String templateCode,
                                                           @RequestParam(required = false) String channel,
                                                           @RequestParam(required = false) String category,
                                                           @RequestParam(required = false) String status,
                                                           @RequestParam(defaultValue = "1") int page,
                                                           @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.success(templateService.list(templateCode, channel, category, status, page, size));
    }

    /**
     * 创建模板（初始 DRAFT、无生效版本）。
     *
     * @param request 创建请求
     * @return 模板头
     */
    @PostMapping
    @RequiresPermission("common:notify-template:write")
    @OperationLog(module = "common", action = "notify-template:create", targetType = "NotifyTemplate",
            targetSpEL = "#a0.templateCode")
    public ApiResponse<NotifyTemplateDto> create(@Valid @RequestBody CreateTemplateRequest request) {
        return ApiResponse.success(templateService.create(request));
    }

    /**
     * 查询模板详情（含版本摘要）。
     *
     * @param id 模板主键
     * @return 模板详情
     */
    @GetMapping("/{id}")
    @RequiresPermission("common:notify-template:read")
    public ApiResponse<NotifyTemplateDetailDto> get(@PathVariable long id) {
        return ApiResponse.success(templateService.get(id));
    }

    /**
     * 修改模板名称（编码、通道、分类不可改）。
     *
     * @param id 模板主键
     * @param request 修改请求
     * @return 模板头
     */
    @PutMapping("/{id}")
    @RequiresPermission("common:notify-template:write")
    @OperationLog(module = "common", action = "notify-template:update", targetType = "NotifyTemplate",
            targetSpEL = "#a0")
    public ApiResponse<NotifyTemplateDto> update(@PathVariable long id,
                                                 @Valid @RequestBody UpdateTemplateRequest request) {
        return ApiResponse.success(templateService.update(id, request));
    }

    /**
     * 启用模板（要求 activeVersion 非空且存在 PUBLISHED 版本）。
     *
     * @param id 模板主键
     * @return 模板头
     */
    @PostMapping("/{id}/enable")
    @RequiresPermission("common:notify-template:write")
    @OperationLog(module = "common", action = "notify-template:enable", targetType = "NotifyTemplate",
            targetSpEL = "#a0")
    public ApiResponse<NotifyTemplateDto> enable(@PathVariable long id) {
        return ApiResponse.success(templateService.enable(id));
    }

    /**
     * 停用模板（仅改模板头状态，不影响已发消息）。
     *
     * @param id 模板主键
     * @return 模板头
     */
    @PostMapping("/{id}/disable")
    @RequiresPermission("common:notify-template:write")
    @OperationLog(module = "common", action = "notify-template:disable", targetType = "NotifyTemplate",
            targetSpEL = "#a0")
    public ApiResponse<NotifyTemplateDto> disable(@PathVariable long id) {
        return ApiResponse.success(templateService.disable(id));
    }

    /**
     * 查询模板的版本摘要列表。
     *
     * @param id 模板主键
     * @return 版本摘要列表
     */
    @GetMapping("/{id}/versions")
    @RequiresPermission("common:notify-template:read")
    public ApiResponse<List<TemplateVersionSummaryDto>> listVersions(@PathVariable long id) {
        return ApiResponse.success(templateService.listVersions(id));
    }

    /**
     * 创建新的草稿版本（versionNo = 当前最大 + 1）。
     *
     * @param id 模板主键
     * @param request 版本请求
     * @return 新版本详情
     */
    @PostMapping("/{id}/versions")
    @RequiresPermission("common:notify-template:write")
    @OperationLog(module = "common", action = "notify-template:create-version", targetType = "NotifyTemplate",
            targetSpEL = "#a0", mask = {"content", "subject"})
    public ApiResponse<TemplateVersionDto> createVersion(@PathVariable long id,
                                                         @Valid @RequestBody CreateTemplateVersionRequest request) {
        return ApiResponse.success(templateService.createVersion(id, request));
    }

    /**
     * 查询版本详情。
     *
     * @param id 模板主键
     * @param versionNo 版本号
     * @return 版本详情
     */
    @GetMapping("/{id}/versions/{versionNo}")
    @RequiresPermission("common:notify-template:read")
    public ApiResponse<TemplateVersionDto> getVersion(@PathVariable long id, @PathVariable long versionNo) {
        return ApiResponse.success(templateService.getVersion(id, versionNo));
    }

    /**
     * 修改草稿版本内容与变量 schema（PUBLISHED/RETIRED 不可改）。
     *
     * @param id 模板主键
     * @param versionNo 版本号
     * @param request 版本修改请求
     * @return 版本详情
     */
    @PutMapping("/{id}/versions/{versionNo}")
    @RequiresPermission("common:notify-template:write")
    @OperationLog(module = "common", action = "notify-template:update-version", targetType = "NotifyTemplate",
            targetSpEL = "#a0", mask = {"content", "subject"})
    public ApiResponse<TemplateVersionDto> updateVersion(@PathVariable long id, @PathVariable long versionNo,
                                                         @Valid @RequestBody UpdateTemplateVersionRequest request) {
        return ApiResponse.success(templateService.updateVersion(id, versionNo, request));
    }

    /**
     * 发布版本：旧 PUBLISHED 退为 RETIRED，新版本 PUBLISHED，并切换模板 activeVersion。
     *
     * @param id 模板主键
     * @param versionNo 版本号
     * @return 发布后的版本详情
     */
    @PostMapping("/{id}/versions/{versionNo}/publish")
    @RequiresPermission("common:notify-template:publish")
    @OperationLog(module = "common", action = "notify-template:publish", targetType = "NotifyTemplate",
            targetSpEL = "#a0")
    public ApiResponse<TemplateVersionDto> publish(@PathVariable long id, @PathVariable long versionNo) {
        return ApiResponse.success(templateService.publish(id, versionNo));
    }

    /**
     * 预览版本渲染结果（不发送、不创建消息）。
     *
     * @param id 模板主键
     * @param versionNo 版本号
     * @param request 预览请求
     * @return 预览结果
     */
    @PostMapping("/{id}/versions/{versionNo}/preview")
    @RequiresPermission("common:notify-template:read")
    public ApiResponse<PreviewTemplateResponse> preview(@PathVariable long id, @PathVariable long versionNo,
                                                        @Valid @RequestBody PreviewTemplateRequest request) {
        return ApiResponse.success(templateService.preview(id, versionNo, request));
    }
}
