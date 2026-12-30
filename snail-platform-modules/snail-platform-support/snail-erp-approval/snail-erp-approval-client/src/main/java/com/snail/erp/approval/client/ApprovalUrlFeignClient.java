package com.snail.erp.approval.client;

import com.snail.erp.approval.api.client.ApprovalStartCommand;
import com.snail.erp.approval.api.client.ApprovalStartResult;
import com.snail.erp.approval.api.client.ApprovalStatusView;
import com.snail.erp.approval.api.client.ApprovalTerminateCommand;
import com.snail.erp.approval.api.client.ApprovalWithdrawCommand;
import com.snail.platform.framework.core.response.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * URL 直连模式的 OpenFeign 审批客户端。
 */
@FeignClient(
        name = "approvalUrlClient",
        contextId = "approvalUrlFeignClient",
        url = "${snail.approval.integration.url}",
        configuration = ApprovalFeignConfiguration.class)
public interface ApprovalUrlFeignClient extends ApprovalRemoteGateway {

    @Override
    @PostMapping("/api/approval/integration/instances/start")
    ApiResponse<ApprovalStartResult> start(@RequestBody ApprovalStartCommand command);

    @Override
    @PostMapping("/api/approval/integration/instances/withdraw")
    ApiResponse<ApprovalStatusView> withdraw(@RequestBody ApprovalWithdrawCommand command);

    @Override
    @GetMapping("/api/approval/integration/instances/{instanceId}/status")
    ApiResponse<ApprovalStatusView> status(@PathVariable("instanceId") String instanceId);

    @Override
    @PostMapping("/api/approval/integration/instances/terminate")
    ApiResponse<ApprovalStatusView> terminate(@RequestBody ApprovalTerminateCommand command);
}
