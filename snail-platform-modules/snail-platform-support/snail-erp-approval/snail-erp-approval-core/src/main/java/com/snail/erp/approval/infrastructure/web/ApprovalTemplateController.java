package com.snail.erp.approval.infrastructure.web;

import com.snail.erp.approval.application.ApprovalTemplateService;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.permission.RequiresPermission;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 审批流程模板接口。 */
@RestController
@RequestMapping("/api/approval/templates")
public class ApprovalTemplateController {

    private final ApprovalTemplateService templates;

    public ApprovalTemplateController(ApprovalTemplateService templates) {
        this.templates = templates;
    }

    @GetMapping
    @RequiresPermission("erp:approval:template:list")
    public ApiResponse<Object> list(@RequestParam(required = false) String category,
                                    @RequestParam(required = false) String keyword) {
        return ApiResponse.success(templates.list(category, keyword));
    }

    @PostMapping
    @RequiresPermission("erp:approval:template:create")
    public ApiResponse<Object> create(@RequestBody Map<String, Object> body) {
        return ApiResponse.success(templates.create(body));
    }

    @GetMapping("/{id}")
    @RequiresPermission("erp:approval:template:list")
    public ApiResponse<Object> detail(@PathVariable long id) {
        return ApiResponse.success(templates.detail(id));
    }

    @DeleteMapping("/{id}")
    @RequiresPermission("erp:approval:template:delete")
    public ApiResponse<Object> delete(@PathVariable long id) {
        templates.delete(id);
        return ApiResponse.success(Map.of("id", id, "deleted", true));
    }
}
