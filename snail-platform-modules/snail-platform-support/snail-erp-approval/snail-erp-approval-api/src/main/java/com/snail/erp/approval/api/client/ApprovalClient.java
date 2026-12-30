package com.snail.erp.approval.api.client;

/**
 * 审批业务 API 契约。
 *
 * <p>业务侧只依赖此接口：本地嵌入模式由审批服务端本地适配器实现，远程模式由
 * OpenFeign 客户端通过服务名或 URL 调用审批服务的集成端点。租户与操作人始终由
 * 审批服务端从可信安全上下文解析，调用方不通过请求体传入。</p>
 */
public interface ApprovalClient {

    /** 发起审批，幂等键或同业务运行中实例命中时返回已有结果。 */
    ApprovalStartResult start(ApprovalStartCommand command);

    /** 发起人撤回审批。 */
    ApprovalStatusView withdraw(ApprovalWithdrawCommand command);

    /** 查询审批状态快照。 */
    ApprovalStatusView status(String instanceId);

    /** 管理员或业务方终止审批。 */
    ApprovalStatusView terminate(ApprovalTerminateCommand command);
}
