package com.snail.erp.approval.client;

import com.snail.erp.approval.api.client.ApprovalStartCommand;
import com.snail.erp.approval.api.client.ApprovalStartResult;
import com.snail.erp.approval.api.client.ApprovalStatusView;
import com.snail.erp.approval.api.client.ApprovalTerminateCommand;
import com.snail.erp.approval.api.client.ApprovalWithdrawCommand;
import com.snail.platform.framework.core.response.ApiResponse;

/**
 * 远程客户端内部传输契约，统一包装审批服务端响应信封。
 */
public interface ApprovalRemoteGateway {

    ApiResponse<ApprovalStartResult> start(ApprovalStartCommand command);

    ApiResponse<ApprovalStatusView> withdraw(ApprovalWithdrawCommand command);

    ApiResponse<ApprovalStatusView> status(String instanceId);

    ApiResponse<ApprovalStatusView> terminate(ApprovalTerminateCommand command);
}
