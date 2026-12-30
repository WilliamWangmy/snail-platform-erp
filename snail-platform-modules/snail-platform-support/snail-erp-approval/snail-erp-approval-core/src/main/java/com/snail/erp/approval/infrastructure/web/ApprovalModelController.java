package com.snail.erp.approval.infrastructure.web;

import com.snail.erp.approval.application.ApprovalModelService;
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

/** 审批流程模型接口：草稿、校验、发布、版本、导入导出与简单配置。 */
@RestController
@RequestMapping("/api/approval/models")
public class ApprovalModelController {

    private final ApprovalModelService models;

    public ApprovalModelController(ApprovalModelService models) {
        this.models = models;
    }

    @GetMapping
    @RequiresPermission("erp:approval:model:list")
    public ApiResponse<Object> list(@RequestParam(defaultValue = "1") int page,
                                    @RequestParam(defaultValue = "20") int size,
                                    @RequestParam(required = false) String keyword,
                                    @RequestParam(required = false) String status) {
        return ApiResponse.success(models.list(page, size, keyword, status));
    }

    @PostMapping
    @RequiresPermission("erp:approval:model:create")
    public ApiResponse<Object> create(@RequestBody Map<String, Object> body) {
        return ApiResponse.success(models.create(body));
    }

    @PostMapping("/import")
    @RequiresPermission("erp:approval:model:import")
    public ApiResponse<Object> importModel(@RequestBody Map<String, Object> body) {
        return ApiResponse.success(models.importModel(body));
    }

    @GetMapping("/{id}")
    @RequiresPermission("erp:approval:model:read")
    public ApiResponse<Object> detail(@PathVariable long id) {
        return ApiResponse.success(models.detail(id));
    }

    @PutMapping({"/{id}", "/{id}/draft"})
    @RequiresPermission("erp:approval:model:update")
    public ApiResponse<Object> update(@PathVariable long id, @RequestBody Map<String, Object> body) {
        return ApiResponse.success(models.update(id, body));
    }

    @DeleteMapping("/{id}")
    @RequiresPermission("erp:approval:model:delete")
    public ApiResponse<Object> delete(@PathVariable long id) {
        return ApiResponse.success(models.disable(id, true));
    }

    @PostMapping("/{id}/validate")
    @RequiresPermission("erp:approval:model:update")
    public ApiResponse<Object> validate(@PathVariable long id, @RequestBody(required = false) Map<String, Object> body) {
        return ApiResponse.success(models.validate(id, body == null ? Map.of() : body));
    }

    @PostMapping("/{id}/publish")
    @RequiresPermission("erp:approval:model:publish")
    public ApiResponse<Object> publish(@PathVariable long id, @RequestBody(required = false) Map<String, Object> body) {
        return ApiResponse.success(models.publish(id, body == null ? Map.of() : body));
    }

    @PostMapping("/{id}/new-version")
    @RequiresPermission("erp:approval:model:update")
    public ApiResponse<Object> newVersion(@PathVariable long id, @RequestBody(required = false) Map<String, Object> body) {
        return ApiResponse.success(models.newVersion(id, body == null ? Map.of() : body));
    }

    @PostMapping("/{id}/disable")
    @RequiresPermission("erp:approval:model:update")
    public ApiResponse<Object> disable(@PathVariable long id) {
        return ApiResponse.success(models.disable(id, true));
    }

    @PostMapping("/{id}/enable")
    @RequiresPermission("erp:approval:model:update")
    public ApiResponse<Object> enable(@PathVariable long id) {
        return ApiResponse.success(models.disable(id, false));
    }

    @GetMapping("/{id}/versions")
    @RequiresPermission("erp:approval:model:read")
    public ApiResponse<Object> versions(@PathVariable long id) {
        return ApiResponse.success(models.versions(id));
    }

    @GetMapping("/{id}/export")
    @RequiresPermission("erp:approval:model:export")
    public ApiResponse<Object> exportModel(@PathVariable long id) {
        return ApiResponse.success(models.exportModel(id));
    }

    @GetMapping("/{id}/simple-config")
    @RequiresPermission("erp:approval:model:read")
    public ApiResponse<Object> simpleConfig(@PathVariable long id) {
        return ApiResponse.success(models.simpleConfig(id));
    }

    @PostMapping("/simple-config")
    @RequiresPermission("erp:approval:model:create")
    public ApiResponse<Object> generateSimpleConfig(@RequestBody Map<String, Object> body) {
        return ApiResponse.success(models.generateSimpleConfig(body));
    }

    @PutMapping("/{id}/simple-config")
    @RequiresPermission("erp:approval:model:update")
    public ApiResponse<Object> saveSimpleConfig(@PathVariable long id, @RequestBody Map<String, Object> body) {
        return ApiResponse.success(models.saveSimpleConfig(id, body));
    }

    @PostMapping("/{id}/simulate")
    @RequiresPermission("erp:approval:model:read")
    public ApiResponse<Object> simulate(@PathVariable long id, @RequestBody(required = false) Map<String, Object> body) {
        return ApiResponse.success(models.simulate(id, body == null ? Map.of() : body));
    }
}
