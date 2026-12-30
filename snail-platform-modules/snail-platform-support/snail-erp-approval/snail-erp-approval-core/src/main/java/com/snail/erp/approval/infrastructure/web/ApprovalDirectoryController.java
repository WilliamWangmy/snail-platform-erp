package com.snail.erp.approval.infrastructure.web;

import com.snail.erp.approval.application.ApprovalDirectoryService;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.permission.RequiresPermission;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 审批目录接口：选人、角色与组织负责人。 */
@RestController
@RequestMapping("/api/approval/directory")
public class ApprovalDirectoryController {

    private final ApprovalDirectoryService directory;

    public ApprovalDirectoryController(ApprovalDirectoryService directory) {
        this.directory = directory;
    }

    @GetMapping("/users")
    @RequiresPermission("erp:approval:task:read")
    public ApiResponse<Object> users(@RequestParam(required = false) String keyword,
                                     @RequestParam(defaultValue = "20") int limit) {
        return ApiResponse.success(directory.searchUsers(keyword, limit));
    }

    @GetMapping("/roles")
    @RequiresPermission("erp:approval:task:read")
    public ApiResponse<Object> roles() {
        return ApiResponse.success(directory.roles());
    }

    @GetMapping("/org-leaders")
    @RequiresPermission("erp:approval:task:read")
    public ApiResponse<Object> orgLeaders(@RequestParam(required = false) String keyword) {
        return ApiResponse.success(directory.orgLeaders(keyword));
    }
}
