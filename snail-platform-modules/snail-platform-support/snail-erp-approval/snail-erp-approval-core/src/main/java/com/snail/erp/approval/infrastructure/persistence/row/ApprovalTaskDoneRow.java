package com.snail.erp.approval.infrastructure.persistence.row;

import java.time.LocalDateTime;

/** 已办任务联表查询行：任务台账字段加平台实例摘要。 */
public class ApprovalTaskDoneRow {

    public Long id;
    public Long instanceId;
    public String businessTitle;
    public String businessType;
    public String businessKey;
    public String instanceStatus;
    public String taskId;
    public String taskName;
    public String action;
    public String comment;
    public String targetUserId;
    public String targetUserName;
    public LocalDateTime occurrenceTime;
    public LocalDateTime createdAt;
}
