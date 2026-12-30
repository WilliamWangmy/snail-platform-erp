package com.snail.erp.approval.infrastructure.web;

import com.snail.erp.approval.application.ApprovalTaskService;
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

/** 审批任务接口：待办已办、办理动作、加签减签与批量审批。 */
@RestController
@RequestMapping("/api/approval/tasks")
public class ApprovalTaskController {

    private final ApprovalTaskService tasks;

    public ApprovalTaskController(ApprovalTaskService tasks) {
        this.tasks = tasks;
    }

    @GetMapping("/todo")
    @RequiresPermission("erp:approval:task:read")
    public ApiResponse<Object> todo(@RequestParam(defaultValue = "1") int page,
                                    @RequestParam(defaultValue = "20") int size,
                                    @RequestParam(required = false) String keyword) {
        return ApiResponse.success(tasks.todo(page, size, keyword));
    }

    @GetMapping("/done")
    @RequiresPermission("erp:approval:task:read")
    public ApiResponse<Object> done(@RequestParam(defaultValue = "1") int page,
                                    @RequestParam(defaultValue = "20") int size,
                                    @RequestParam(required = false) String keyword) {
        return ApiResponse.success(tasks.done(page, size, keyword));
    }

    @GetMapping("/counts")
    @RequiresPermission("erp:approval:task:read")
    public ApiResponse<Object> counts() {
        return ApiResponse.success(tasks.counts());
    }

    @GetMapping("/{taskId}/next-nodes")
    @RequiresPermission("erp:approval:task:read")
    public ApiResponse<Object> nextNodes(@PathVariable String taskId,
                                         @RequestParam(required = false) String targetNodeId) {
        return ApiResponse.success(tasks.nextNodes(taskId, targetNodeId));
    }

    @GetMapping("/{taskId}")
    @RequiresPermission("erp:approval:task:read")
    public ApiResponse<Object> detail(@PathVariable String taskId) {
        return ApiResponse.success(tasks.task(taskId));
    }

    @PostMapping("/{taskId}/claim")
    @RequiresPermission("erp:approval:task:claim")
    public ApiResponse<Object> claim(@PathVariable String taskId) {
        return ApiResponse.success(tasks.claim(taskId));
    }

    @PostMapping("/{taskId}/release")
    @RequiresPermission("erp:approval:task:claim")
    public ApiResponse<Object> release(@PathVariable String taskId) {
        return ApiResponse.success(tasks.release(taskId));
    }

    @PostMapping("/{taskId}/approve")
    @RequiresPermission("erp:approval:task:approve")
    public ApiResponse<Object> approve(@PathVariable String taskId,
                                       @RequestBody(required = false) Map<String, Object> body) {
        return ApiResponse.success(tasks.approve(taskId, body == null ? Map.of() : body));
    }

    @PostMapping("/{taskId}/reject")
    @RequiresPermission("erp:approval:task:reject")
    public ApiResponse<Object> reject(@PathVariable String taskId,
                                      @RequestBody(required = false) Map<String, Object> body) {
        return ApiResponse.success(tasks.reject(taskId, body == null ? Map.of() : body));
    }

    @PostMapping("/{taskId}/return")
    @RequiresPermission("erp:approval:task:reject")
    public ApiResponse<Object> returnTask(@PathVariable String taskId, @RequestBody Map<String, Object> body) {
        return ApiResponse.success(tasks.returnTask(taskId, body));
    }

    @PostMapping("/{taskId}/transfer")
    @RequiresPermission("erp:approval:task:transfer")
    public ApiResponse<Object> transfer(@PathVariable String taskId, @RequestBody Map<String, Object> body) {
        return ApiResponse.success(tasks.transfer(taskId, body));
    }

    @PostMapping("/{taskId}/delegate")
    @RequiresPermission("erp:approval:task:delegate")
    public ApiResponse<Object> delegate(@PathVariable String taskId, @RequestBody Map<String, Object> body) {
        return ApiResponse.success(tasks.delegate(taskId, body));
    }

    @PostMapping("/{taskId}/resolve")
    @RequiresPermission("erp:approval:task:approve")
    public ApiResponse<Object> resolve(@PathVariable String taskId,
                                       @RequestBody(required = false) Map<String, Object> body) {
        return ApiResponse.success(tasks.resolve(taskId, body == null ? Map.of() : body));
    }

    @PostMapping("/{taskId}/add-sign")
    @RequiresPermission("erp:approval:task:add-sign")
    public ApiResponse<Object> addSign(@PathVariable String taskId, @RequestBody Map<String, Object> body) {
        return ApiResponse.success(tasks.addSign(taskId, body));
    }

    @PostMapping("/remove-sign")
    @RequiresPermission("erp:approval:task:remove-sign")
    public ApiResponse<Object> removeSign(@RequestBody Map<String, Object> body) {
        return ApiResponse.success(tasks.removeSign(body));
    }

    @GetMapping("/{taskId}/comments")
    @RequiresPermission("erp:approval:task:read")
    public ApiResponse<Object> comments(@PathVariable String taskId) {
        return ApiResponse.success(tasks.comments(taskId));
    }

    @PostMapping("/batch-approve")
    @RequiresPermission("erp:approval:task:batch")
    public ApiResponse<Object> batchApprove(@RequestBody Map<String, Object> body) {
        return ApiResponse.success(tasks.batchApprove(body));
    }

    @PostMapping("/batch-reject")
    @RequiresPermission("erp:approval:task:batch")
    public ApiResponse<Object> batchReject(@RequestBody Map<String, Object> body) {
        return ApiResponse.success(tasks.batchReject(body));
    }
}
