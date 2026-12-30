package com.snail.erp.approval.api.facade;

/** 业务侧统一嵌入调用合同，嵌入与远程形态使用同一语义。 */
public interface ApprovalFacade {

    /** 发起审批。 */
    ApprovalStartResult start(ApprovalStartCommand command);

    /** 发起人撤回审批。 */
    void withdraw(ApprovalWithdrawCommand command);

    /** 查询审批状态。 */
    ApprovalStatusView status(String instanceId);

    /** 终止审批。 */
    void terminate(ApprovalTerminateCommand command);
}
