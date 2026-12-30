package com.snail.erp.approval.api.event;

/** 审批实例终态结果，供业务方幂等消费。 */
public enum ApprovalOutcome {
    /** 审批通过。 */
    APPROVED,
    /** 审批驳回或超时自动驳回。 */
    REJECTED,
    /** 发起人撤回。 */
    WITHDRAWN,
    /** 管理员终止或业务取消。 */
    TERMINATED
}
