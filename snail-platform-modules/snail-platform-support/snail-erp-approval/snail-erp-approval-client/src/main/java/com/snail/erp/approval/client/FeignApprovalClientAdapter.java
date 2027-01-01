package com.snail.erp.approval.client;

import com.snail.erp.approval.api.client.ApprovalClient;
import com.snail.erp.approval.api.client.ApprovalStartCommand;
import com.snail.erp.approval.api.client.ApprovalStartResult;
import com.snail.erp.approval.api.client.ApprovalStatusView;
import com.snail.erp.approval.api.client.ApprovalTerminateCommand;
import com.snail.erp.approval.api.client.ApprovalWithdrawCommand;
import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.error.CommonErrorCode;
import com.snail.platform.framework.core.response.ApiResponse;
import feign.FeignException;
import java.util.function.Supplier;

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
        return invoke(() -> gateway.start(command));
    }

    @Override
    public ApprovalStatusView withdraw(ApprovalWithdrawCommand command) {
        return invoke(() -> gateway.withdraw(command));
    }

    @Override
    public ApprovalStatusView status(String instanceId) {
        return invoke(() -> gateway.status(instanceId));
    }

    @Override
    public ApprovalStatusView terminate(ApprovalTerminateCommand command) {
        return invoke(() -> gateway.terminate(command));
    }

    /** 统一处理传输层异常（连接失败、超时、无可用实例）为 SERVICE_UNAVAILABLE。 */
    private static <T> T invoke(Supplier<ApiResponse<T>> call) {
        try {
            return unwrap(call.get());
        } catch (BizException ex) {
            throw ex;
        } catch (FeignException ex) {
            throw new BizException(CommonErrorCode.SERVICE_UNAVAILABLE, "approval.error.remote_call_failed");
        }
    }

    private static <T> T unwrap(ApiResponse<T> response) {
        if (response == null || !ApiResponse.SUCCESS_CODE.equals(response.code())) {
            throw BizException.conflict("approval.error.remote_response_invalid");
        }
        return response.data();
    }
}
