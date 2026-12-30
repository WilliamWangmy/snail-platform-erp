package com.snail.erp.common.infrastructure.web.notify;

import com.snail.erp.common.api.dto.CursorPageResult;
import com.snail.erp.common.api.notify.AnnouncementSummaryDto;
import com.snail.erp.common.api.notify.MyAnnouncementDetailDto;
import com.snail.erp.common.api.notify.ReadResponse;
import com.snail.erp.common.application.notify.AnnouncementApplicationService;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.permission.NoPermissionRequired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 当前用户公告接口（前缀 /api/v1/common/notify/my/announcements）。
 *
 * <p>仅返回当前租户已发布、在时间窗内且受众匹配的公告；用户身份只从安全上下文获取；属认证自助接口，无需功能权限（显式标注 {@link NoPermissionRequired}）。</p>
 */
@RestController
@NoPermissionRequired
@RequestMapping("/api/v1/common/notify/my/announcements")
public class MyAnnouncementController {

    /** 公告应用服务。 */
    private final AnnouncementApplicationService announcementService;

    /**
     * 创建当前用户公告控制器。
     *
     * @param announcementService 公告应用服务
     */
    public MyAnnouncementController(AnnouncementApplicationService announcementService) {
        this.announcementService = announcementService;
    }

    /**
     * 游标分页查询本人可见公告（置顶、优先级、发布时间、ID 倒序）。
     *
     * @param unreadOnly 是否仅未读
     * @param category 分类
     * @param cursor 游标
     * @param size 每页数量
     * @return 游标分页结果
     */
    @GetMapping
    public ApiResponse<CursorPageResult<AnnouncementSummaryDto>> list(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.success(announcementService.myFeed(unreadOnly, category, cursor, size));
    }

    /**
     * 查询本人可见公告详情（按当前语言回退正文与标题，含附件列表）。
     *
     * @param id 公告主键
     * @return 公告详情
     */
    @GetMapping("/{id}")
    public ApiResponse<MyAnnouncementDetailDto> detail(@PathVariable long id) {
        return ApiResponse.success(announcementService.myDetail(id));
    }

    /**
     * 标记本人已读可见公告（幂等，重复返回原已读时间）。
     *
     * @param id 公告主键
     * @return 公告 ID 与已读时间
     */
    @PostMapping("/{id}/read")
    public ApiResponse<ReadResponse> markRead(@PathVariable long id) {
        return ApiResponse.success(announcementService.markRead(id));
    }
}
