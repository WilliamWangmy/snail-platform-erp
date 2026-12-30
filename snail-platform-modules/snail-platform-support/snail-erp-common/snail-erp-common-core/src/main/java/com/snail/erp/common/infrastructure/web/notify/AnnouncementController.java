package com.snail.erp.common.infrastructure.web.notify;

import com.snail.erp.common.api.notify.AnnouncementAdminDetailDto;
import com.snail.erp.common.api.notify.AnnouncementStatsDto;
import com.snail.erp.common.api.notify.AnnouncementSummaryDto;
import com.snail.erp.common.api.notify.UpsertAnnouncementRequest;
import com.snail.erp.common.application.notify.AnnouncementApplicationService;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.framework.web.operationlog.OperationLog;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 公告管理接口（前缀 /api/v1/common/notify/announcements）。
 */
@RestController
@RequestMapping("/api/v1/common/notify/announcements")
public class AnnouncementController {

    /** 公告应用服务。 */
    private final AnnouncementApplicationService announcementService;

    /**
     * 创建公告控制器。
     *
     * @param announcementService 公告应用服务
     */
    public AnnouncementController(AnnouncementApplicationService announcementService) {
        this.announcementService = announcementService;
    }

    /**
     * 分页查询公告（可按状态、分类、标题关键字过滤）。
     *
     * @param status 状态
     * @param category 分类
     * @param keyword 标题关键字
     * @param page 页码
     * @param size 每页数量
     * @return 分页公告摘要
     */
    @GetMapping
    @RequiresPermission("common:announcement:read")
    public ApiResponse<PageResult<AnnouncementSummaryDto>> list(@RequestParam(required = false) String status,
                                                                @RequestParam(required = false) String category,
                                                                @RequestParam(required = false) String keyword,
                                                                @RequestParam(defaultValue = "1") Integer page,
                                                                @RequestParam(defaultValue = "20") Integer size) {
        return ApiResponse.success(announcementService.listAdmin(status, category, keyword, page, size));
    }

    /**
     * 创建公告草稿（清洗正文、校验受众与附件并绑定文件）。
     *
     * @param request 公告请求
     * @return 管理端公告详情
     */
    @PostMapping
    @RequiresPermission("common:announcement:write")
    @OperationLog(module = "common", action = "announcement:create", targetType = "Announcement",
            targetSpEL = "#a0.announcementCode", mask = {"content", "title", "targetUserIds"})
    public ApiResponse<AnnouncementAdminDetailDto> create(@Valid @RequestBody UpsertAnnouncementRequest request) {
        return ApiResponse.success(announcementService.createAnnouncement(request));
    }

    /**
     * 查询管理端公告详情（全部语言、目标用户、附件与发布信息）。
     *
     * @param id 公告主键
     * @return 管理端公告详情
     */
    @GetMapping("/{id}")
    @RequiresPermission("common:announcement:read")
    public ApiResponse<AnnouncementAdminDetailDto> get(@PathVariable long id) {
        return ApiResponse.success(announcementService.getAdminDetail(id));
    }

    /**
     * 编辑草稿或待发布公告（仅 DRAFT/SCHEDULED 可改，编码不可改）。
     *
     * @param id 公告主键
     * @param request 公告请求
     * @return 管理端公告详情
     */
    @PutMapping("/{id}")
    @RequiresPermission("common:announcement:write")
    @OperationLog(module = "common", action = "announcement:update", targetType = "Announcement",
            targetSpEL = "#a0", mask = {"content", "title", "targetUserIds"})
    public ApiResponse<AnnouncementAdminDetailDto> update(@PathVariable long id,
                                                          @Valid @RequestBody UpsertAnnouncementRequest request) {
        return ApiResponse.success(announcementService.updateAnnouncement(id, request));
    }

    /**
     * 发布公告：publishAt 为空或已到则立即 PUBLISHED，否则 SCHEDULED。
     *
     * @param id 公告主键
     * @return 管理端公告详情
     */
    @PostMapping("/{id}/publish")
    @RequiresPermission("common:announcement:publish")
    @OperationLog(module = "common", action = "announcement:publish", targetType = "Announcement",
            targetSpEL = "#a0")
    public ApiResponse<AnnouncementAdminDetailDto> publish(@PathVariable long id) {
        return ApiResponse.success(announcementService.publish(id));
    }

    /**
     * 撤回公告（仅 SCHEDULED/PUBLISHED 可撤回，已撤回幂等返回）。
     *
     * @param id 公告主键
     * @return 管理端公告详情
     */
    @PostMapping("/{id}/withdraw")
    @RequiresPermission("common:announcement:withdraw")
    @OperationLog(module = "common", action = "announcement:withdraw", targetType = "Announcement",
            targetSpEL = "#a0")
    public ApiResponse<AnnouncementAdminDetailDto> withdraw(@PathVariable long id) {
        return ApiResponse.success(announcementService.withdraw(id));
    }

    /**
     * 查询公告已读统计（ALL 受众的 targetCount/readRate 为 null）。
     *
     * @param id 公告主键
     * @return 已读统计
     */
    @GetMapping("/{id}/stats")
    @RequiresPermission("common:announcement:read")
    public ApiResponse<AnnouncementStatsDto> stats(@PathVariable long id) {
        return ApiResponse.success(announcementService.stats(id));
    }
}
