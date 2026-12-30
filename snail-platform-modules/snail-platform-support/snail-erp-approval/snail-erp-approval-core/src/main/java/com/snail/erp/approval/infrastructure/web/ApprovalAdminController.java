package com.snail.erp.approval.infrastructure.web;

import com.snail.erp.approval.application.ApprovalAdminService;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.permission.RequiresPermission;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 审批管理接口：定义状态、在途实例、作业审计与租户配置。 */
@RestController
@RequestMapping("/api/approval")
public class ApprovalAdminController {

    private final ApprovalAdminService admin;

    public ApprovalAdminController(ApprovalAdminService admin) {
        this.admin = admin;
    }

    @GetMapping("/definitions")
    @RequiresPermission("erp:approval:admin:definition")
    public ApiResponse<Object> definitions(@RequestParam(defaultValue = "1") int page,
                                           @RequestParam(defaultValue = "20") int size,
                                           @RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String status) {
        return ApiResponse.success(admin.definitions(page, size, keyword, status));
    }

    @GetMapping("/definitions/{id}/xml")
    @RequiresPermission("erp:approval:admin:definition")
    public ApiResponse<Object> definitionXml(@PathVariable long id) {
        return ApiResponse.success(admin.definitionXml(id));
    }

    @PostMapping("/definitions/{id}/suspend")
    @RequiresPermission("erp:approval:admin:definition")
    public ApiResponse<Object> suspend(@PathVariable long id) {
        return ApiResponse.success(admin.setDefinitionStatus(id, false));
    }

    @PostMapping("/definitions/{id}/activate")
    @RequiresPermission("erp:approval:admin:definition")
    public ApiResponse<Object> activate(@PathVariable long id) {
        return ApiResponse.success(admin.setDefinitionStatus(id, true));
    }

    @GetMapping("/admin/instances")
    @RequiresPermission("erp:approval:admin:instance")
    public ApiResponse<Object> instances(@RequestParam(defaultValue = "1") int page,
                                         @RequestParam(defaultValue = "20") int size,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) String keyword) {
        return ApiResponse.success(admin.instances(page, size, status, keyword));
    }

    @GetMapping("/admin/jobs")
    @RequiresPermission("erp:approval:admin:job")
    public ApiResponse<Object> jobs() {
        return ApiResponse.success(admin.jobs());
    }

    @GetMapping("/admin/deadletters")
    @RequiresPermission("erp:approval:admin:job")
    public ApiResponse<Object> deadLetters() {
        return ApiResponse.success(admin.deadLetters());
    }

    @PostMapping("/admin/jobs/{jobId}/retry")
    @RequiresPermission("erp:approval:admin:job")
    public ApiResponse<Object> retryJobById(@PathVariable String jobId,
                                            @RequestParam(defaultValue = "TIMER") String type) {
        return ApiResponse.success(admin.retryJob(type, jobId));
    }

    @PostMapping("/admin/jobs/{type}/{jobId}/retry")
    @RequiresPermission("erp:approval:admin:job")
    public ApiResponse<Object> retryJob(@PathVariable String type, @PathVariable String jobId) {
        return ApiResponse.success(admin.retryJob(type, jobId));
    }

    @PostMapping("/admin/outbox/{id}/retry")
    @RequiresPermission("erp:approval:admin:job")
    public ApiResponse<Object> retryOutbox(@PathVariable long id) {
        return ApiResponse.success(admin.retryOutbox(id));
    }

    @GetMapping("/admin/audit-logs")
    @RequiresPermission("erp:approval:admin:audit")
    public ApiResponse<Object> auditLogs(@RequestParam(defaultValue = "1") int page,
                                         @RequestParam(defaultValue = "20") int size,
                                         @RequestParam(required = false) String action) {
        return ApiResponse.success(admin.auditLogs(page, size, action));
    }

    @GetMapping("/admin/tenant-config")
    @RequiresPermission("erp:approval:admin:tenant-config")
    public ApiResponse<Object> tenantConfig() {
        return ApiResponse.success(admin.tenantConfig());
    }

    @PutMapping("/admin/tenant-config")
    @RequiresPermission("erp:approval:admin:tenant-config")
    public ApiResponse<Object> updateTenantConfig(@RequestBody Map<String, Object> body) {
        return ApiResponse.success(admin.updateTenantConfig(body));
    }

    @GetMapping("/admin/remote-services")
    @RequiresPermission("erp:approval:admin:tenant-config")
    public ApiResponse<Object> remoteServices() {
        return ApiResponse.success(admin.remoteServices());
    }

    @PostMapping("/admin/remote-services")
    @RequiresPermission("erp:approval:admin:tenant-config")
    public ApiResponse<Object> saveRemoteService(@RequestBody Map<String, Object> body) {
        return ApiResponse.success(admin.saveRemoteService(body));
    }

    @DeleteMapping("/admin/remote-services/{id}")
    @RequiresPermission("erp:approval:admin:tenant-config")
    public ApiResponse<Object> deleteRemoteService(@PathVariable long id) {
        return ApiResponse.success(admin.deleteRemoteService(id));
    }

    @GetMapping({"/health", "/admin/health"})
    @RequiresPermission("erp:approval:task:read")
    public ApiResponse<Object> health() {
        return ApiResponse.success(admin.health());
    }
}
