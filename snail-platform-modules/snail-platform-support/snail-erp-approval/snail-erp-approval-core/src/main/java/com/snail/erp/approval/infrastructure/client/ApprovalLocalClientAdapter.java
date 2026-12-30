package com.snail.erp.approval.infrastructure.client;

import com.snail.erp.approval.api.client.ApprovalClient;
import com.snail.erp.approval.api.client.ApprovalStartCommand;
import com.snail.erp.approval.api.client.ApprovalStartResult;
import com.snail.erp.approval.api.client.ApprovalStatusView;
import com.snail.erp.approval.api.client.ApprovalTerminateCommand;
import com.snail.erp.approval.api.client.ApprovalWithdrawCommand;
import com.snail.erp.approval.application.ApprovalInstanceService;

/**
 * 本地嵌入模式的审批业务客户端适配器。
 *
 * <p>直接调用同进程的服务实现，不经过 HTTP；租户、操作人、权限仍由审批服务层
 * 从当前安全上下文解析，不信任命令对象中的身份信息。</p>
 */
public class ApprovalLocalClientAdapter implements ApprovalClient {

    private final ApprovalInstanceService instances;

    public ApprovalLocalClientAdapter(ApprovalInstanceService instances) {
        this.instances = instances;
    }

    @Override
    public ApprovalStartResult start(ApprovalStartCommand command) {
        return instances.start(command);
    }

    @Override
    public ApprovalStatusView withdraw(ApprovalWithdrawCommand command) {
        return instances.withdraw(command);
    }

    @Override
    public ApprovalStatusView status(String instanceId) {
        return instances.status(instanceId);
    }

    @Override
    public ApprovalStatusView terminate(ApprovalTerminateCommand command) {
        return instances.terminate(command);
    }
}
