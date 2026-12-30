package com.snail.erp.approval.client;

import com.snail.erp.approval.api.client.ApprovalClient;
import com.snail.erp.approval.api.client.ApprovalStartCommand;
import com.snail.erp.approval.api.client.ApprovalStartResult;
import com.snail.erp.approval.api.client.ApprovalStatusView;
import com.snail.erp.approval.api.client.ApprovalTerminateCommand;
import com.snail.erp.approval.api.client.ApprovalWithdrawCommand;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.response.ApiResponse;

/**
 * 将 OpenFeign 传输层响应转换为业务侧统一 {@link ApprovalClient} 结果。
 */
public class FeignApprovalClientAdapter implements ApprovalClient {

    private final ApprovalRemoteGateway gateway;

    public FeignApprovalClientAdapter(ApprovalRemoteGateway gateway) {
        this.gateway = gateway;
    }

    @Override
    public ApprovalStartResult start(ApprovalStartCommand command) {
        return unwrap(gateway.start(command));
    }

    @Override
    public ApprovalStatusView withdraw(ApprovalWithdrawCommand command) {
        return unwrap(gateway.withdraw(command));
    }

    @Override
    public ApprovalStatusView status(String instanceId) {
        return unwrap(gateway.status(instanceId));
    }

    @Override
    public ApprovalStatusView terminate(ApprovalTerminateCommand command) {
        return unwrap(gateway.terminate(command));
    }

    private static <T> T unwrap(ApiResponse<T> response) {
        if (response == null || !ApiResponse.SUCCESS_CODE.equals(response.code())) {
            throw BizException.conflict("approval.error.remote_response_invalid");
        }
        return response.data();
    }
}
