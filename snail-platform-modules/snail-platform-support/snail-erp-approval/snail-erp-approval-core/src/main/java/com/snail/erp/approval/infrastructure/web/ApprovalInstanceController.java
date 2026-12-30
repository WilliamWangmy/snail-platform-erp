package com.snail.erp.approval.infrastructure.web;

import com.snail.erp.approval.application.ApprovalInstanceService;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.permission.RequiresPermission;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/** 审批实例接口：发起、查询、跟踪、撤回、终止、催办与迁移。 */
@RestController
@RequestMapping("/api/approval/instances")
public class ApprovalInstanceController {

    private final ApprovalInstanceService instances;

    public ApprovalInstanceController(ApprovalInstanceService instances) {
        this.instances = instances;
    }

    @PostMapping
    @RequiresPermission("erp:approval:instance:start")
    public ApiResponse<Object> start(@RequestBody Map<String, Object> body) {
        return ApiResponse.success(instances.start(body));
    }

    @GetMapping("/started")
    @RequiresPermission("erp:approval:instance:start")
    public ApiResponse<Object> started(@RequestParam(defaultValue = "1") int page,
                                      @RequestParam(defaultValue = "20") int size,
                                      @RequestParam(required = false) String status) {
        return ApiResponse.success(instances.started(page, size, status));
    }

    @GetMapping("/{id}")
    @RequiresPermission("erp:approval:instance:read")
    public ApiResponse<Object> detail(@PathVariable long id) {
        return ApiResponse.success(instances.detail(id));
    }

    @GetMapping("/{id}/trace")
    @RequiresPermission("erp:approval:instance:read")
    public ApiResponse<Object> trace(@PathVariable long id) {
        return ApiResponse.success(instances.trace(id));
    }

    @PostMapping("/{id}/withdraw")
    @RequiresPermission("erp:approval:instance:withdraw")
    public ApiResponse<Object> withdraw(@PathVariable long id, @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> input = new java.util.LinkedHashMap<>();
        if (body != null) {
            input.putAll(body);
        }
        input.put("instanceId", id);
        return ApiResponse.success(instances.withdraw(input));
    }

    @PostMapping("/{id}/terminate")
    @RequiresPermission("erp:approval:admin:instance")
    public ApiResponse<Object> terminate(@PathVariable long id, @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> input = new java.util.LinkedHashMap<>();
        if (body != null) {
            input.putAll(body);
        }
        input.put("instanceId", id);
        return ApiResponse.success(instances.terminate(input));
    }

    @PostMapping("/{id}/notify")
    @RequiresPermission("erp:approval:instance:notify")
    public ApiResponse<Object> notify(@PathVariable long id, @RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> input = new java.util.LinkedHashMap<>();
        if (body != null) {
            input.putAll(body);
        }
        input.put("instanceId", id);
        return ApiResponse.success(instances.notify(input));
    }

    @PostMapping("/{id}/migrate")
    @RequiresPermission("erp:approval:admin:instance")
    public ApiResponse<Object> migrate(@PathVariable long id, @RequestBody Map<String, Object> body) {
        return ApiResponse.success(instances.migrate(id, body));
    }
}
