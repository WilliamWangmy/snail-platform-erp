package com.snail.erp.approval.infrastructure.persistence.row;

import java.time.LocalDateTime;

/** 抄送分页查询行：抄送台账字段与审批实例展示字段。 */
public class ApprovalMessageCcItemRow {

    public Long id;
    public Long instanceId;
    public String userId;
    public String userName;
    public String nodeKey;
    public LocalDateTime readAt;
    public LocalDateTime createdAt;
    public String businessType;
    public String businessKey;
    public String businessTitle;
    public String instanceStatus;
}
