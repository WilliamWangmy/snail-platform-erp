package com.snail.erp.approval.infrastructure.web;

import com.snail.erp.approval.application.ApprovalMessageService;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.permission.RequiresPermission;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 抄送与站内消息接口。 */
@RestController
@RequestMapping("/api/approval")
public class ApprovalMessageController {

    private final ApprovalMessageService messages;

    public ApprovalMessageController(ApprovalMessageService messages) {
        this.messages = messages;
    }

    @GetMapping("/cc")
    @RequiresPermission("erp:approval:task:read")
    public ApiResponse<Object> cc(@RequestParam(defaultValue = "1") int page,
                                  @RequestParam(defaultValue = "20") int size,
                                  @RequestParam(defaultValue = "false") boolean unreadOnly) {
        return ApiResponse.success(messages.cc(page, size, unreadOnly));
    }

    @PostMapping("/cc/{id}/read")
    @RequiresPermission("erp:approval:task:read")
    public ApiResponse<Object> readCc(@PathVariable long id) {
        return ApiResponse.success(messages.markCcRead(id));
    }

    @PostMapping("/cc/read-all")
    @RequiresPermission("erp:approval:task:read")
    public ApiResponse<Object> readAllCc() {
        return ApiResponse.success(messages.markAllRead());
    }

    @GetMapping("/notifications")
    @RequiresPermission("erp:approval:task:read")
    public ApiResponse<Object> notifications(@RequestParam(defaultValue = "1") int page,
                                             @RequestParam(defaultValue = "20") int size,
                                             @RequestParam(defaultValue = "false") boolean unreadOnly) {
        return ApiResponse.success(messages.notifications(page, size, unreadOnly));
    }

    @PostMapping("/notifications/{id}/read")
    @RequiresPermission("erp:approval:task:read")
    public ApiResponse<Object> readNotification(@PathVariable long id) {
        return ApiResponse.success(messages.markNotificationRead(id));
    }

    @PostMapping("/notifications/read-all")
    @RequiresPermission("erp:approval:task:read")
    public ApiResponse<Object> readAllNotifications() {
        return ApiResponse.success(messages.markAllRead());
    }

    @GetMapping("/notifications/unread-counts")
    @RequiresPermission("erp:approval:task:read")
    public ApiResponse<Object> unreadCounts() {
        return ApiResponse.success(messages.unreadCounts());
    }
}
