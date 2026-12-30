package com.snail.erp.approval.api.spi;

import java.util.Map;

/** 业务数据端口：业务摘要、撤回许可与表单字段权限由宿主提供。 */
public interface ApprovalBusinessDataPort {

    /** 获取业务摘要快照。 */
    Map<String, Object> subjectSnapshot(String businessType, String businessKey);

    /** 是否允许撤回。 */
    boolean canWithdraw(String businessType, String businessKey);
}
