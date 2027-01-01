package com.snail.erp.approval.infrastructure.web;

import com.snail.erp.approval.api.client.ApprovalStartCommand;
import com.snail.erp.approval.api.client.ApprovalStartResult;
import com.snail.erp.approval.api.client.ApprovalStatusView;
import com.snail.erp.approval.api.client.ApprovalTerminateCommand;
import com.snail.erp.approval.api.client.ApprovalWithdrawCommand;
import com.snail.erp.approval.application.ApprovalInstanceService;
import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.security.permission.RequiresPermission;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 审批服务的内部业务 API（OpenFeign 远程模式入口）。
 *
 * <p>身份与租户由平台鉴权链解析；远程客户端只负责传输命令。
 * 本地嵌入模式由 {@code ApprovalLocalClientAdapter} 直接调用同一服务实现。</p>
 */
@RestController
@RequestMapping("/api/approval/integration/instances")
public class ApprovalIntegrationController {

    private final ApprovalInstanceService instances;

    public ApprovalIntegrationController(ApprovalInstanceService instances) {
        this.instances = instances;
    }

    @PostMapping("/start")
    @RequiresPermission("approval:instance:start")
    public ApiResponse<ApprovalStartResult> start(@RequestBody ApprovalStartCommand command) {
        return ApiResponse.success(instances.start(command));
    }

    @PostMapping("/withdraw")
    @RequiresPermission("approval:instance:withdraw")
    public ApiResponse<ApprovalStatusView> withdraw(@RequestBody ApprovalWithdrawCommand command) {
        return ApiResponse.success(instances.withdraw(command));
    }

    @GetMapping("/{instanceId}/status")
    @RequiresPermission("approval:instance:read")
    public ApiResponse<ApprovalStatusView> status(@PathVariable("instanceId") String instanceId) {
        return ApiResponse.success(instances.status(instanceId));
    }

    @PostMapping("/terminate")
    @RequiresPermission("approval:admin:instance")
    public ApiResponse<ApprovalStatusView> terminate(@RequestBody ApprovalTerminateCommand command) {
        return ApiResponse.success(instances.terminate(command));
    }
}
