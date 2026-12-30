package com.snail.erp.common.infrastructure.web.notify;

import com.snail.erp.common.api.dto.CursorPageResult;
import com.snail.erp.common.api.notify.InboxMessageDetailDto;
import com.snail.erp.common.api.notify.InboxMessageDto;
import com.snail.erp.common.api.notify.NotifyPreferenceDto;
import com.snail.erp.common.api.notify.ReadAllRequest;
import com.snail.erp.common.api.notify.ReadAllResponse;
import com.snail.erp.common.api.notify.UnreadSummaryDto;
import com.snail.erp.common.api.notify.UpdatePreferencesRequest;
import com.snail.erp.common.application.notify.NotificationInboxService;
import com.snail.erp.common.application.notify.NotifyPreferenceService;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.permission.NoPermissionRequired;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 当前用户站内信与偏好接口（前缀 /api/v1/common/notify/my）。
 *
 * <p>用户身份只从安全上下文获取，不接收前端传入的 userId；属认证自助接口，无需功能权限（显式标注 {@link NoPermissionRequired}）。</p>
 */
@RestController
@NoPermissionRequired
@RequestMapping("/api/v1/common/notify/my")
public class MyNotificationController {

    /** 收件箱服务。 */
    private final NotificationInboxService inboxService;
    /** 偏好服务。 */
    private final NotifyPreferenceService preferenceService;

    /**
     * 创建当前用户通知控制器。
     *
     * @param inboxService 收件箱服务
     * @param preferenceService 偏好服务
     */
    public MyNotificationController(NotificationInboxService inboxService,
                                    NotifyPreferenceService preferenceService) {
        this.inboxService = inboxService;
        this.preferenceService = preferenceService;
    }

    /**
     * 游标分页查询本人站内信（未删除、未归档、未过期）。
     *
     * @param unreadOnly 是否仅未读
     * @param category 分类
     * @param cursor 游标
     * @param size 每页数量
     * @return 游标分页结果
     */
    @GetMapping("/notifications")
    public ApiResponse<CursorPageResult<InboxMessageDto>> listNotifications(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer size) {
        return ApiResponse.success(inboxService.listMyNotifications(unreadOnly, category, cursor, size));
    }

    /**
     * 查询本人某条站内信详情。
     *
     * @param id 收件箱条目主键
     * @return 站内信详情
     */
    @GetMapping("/notifications/{id}")
    public ApiResponse<InboxMessageDetailDto> getNotification(@PathVariable long id) {
        return ApiResponse.success(inboxService.getMyNotification(id));
    }

    /**
     * 标记本人某条站内信已读（幂等）。
     *
     * @param id 收件箱条目主键
     * @return 标记后的条目摘要
     */
    @PostMapping("/notifications/{id}/read")
    public ApiResponse<InboxMessageDto> markRead(@PathVariable long id) {
        return ApiResponse.success(inboxService.markRead(id));
    }

    /**
     * 一键全部已读（可按分类限定，仅本人未读、未删除、未归档、未过期）。
     *
     * @param request 可选分类请求体
     * @return 更新数量
     */
    @PostMapping("/notifications/read-all")
    public ApiResponse<ReadAllResponse> markAllRead(@RequestBody(required = false) ReadAllRequest request) {
        String category = request == null ? null : request.category();
        return ApiResponse.success(inboxService.markAllRead(category));
    }

    /**
     * 归档本人某条站内信（幂等）。
     *
     * @param id 收件箱条目主键
     * @return 归档后的条目摘要
     */
    @PostMapping("/notifications/{id}/archive")
    public ApiResponse<InboxMessageDto> archive(@PathVariable long id) {
        return ApiResponse.success(inboxService.archive(id));
    }

    /**
     * 软删除本人某条站内信（幂等）。
     *
     * @param id 收件箱条目主键
     * @return 无响应体的 204 成功响应
     */
    @DeleteMapping("/notifications/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        inboxService.delete(id);
        return ResponseEntity.noContent().build();
    }

    /**
     * 查询本人未读汇总（站内信 + 公告）。
     *
     * @return 未读汇总
     */
    @GetMapping("/unread-summary")
    public ApiResponse<UnreadSummaryDto> unreadSummary() {
        return ApiResponse.success(inboxService.unreadSummary());
    }

    /**
     * 查询本人通知偏好（按系统与模板分类汇总，缺失默认开启）。
     *
     * @return 偏好列表
     */
    @GetMapping("/preferences")
    public ApiResponse<List<NotifyPreferenceDto>> getPreferences() {
        return ApiResponse.success(preferenceService.getMyPreferences());
    }

    /**
     * 更新本人通知偏好（逐项 upsert；强制分类不允许关闭）。
     *
     * @param request 更新请求
     * @return 更新后的偏好列表
     */
    @PutMapping("/preferences")
    public ApiResponse<List<NotifyPreferenceDto>> updatePreferences(
            @Valid @RequestBody UpdatePreferencesRequest request) {
        return ApiResponse.success(preferenceService.updateMyPreferences(request));
    }
}
