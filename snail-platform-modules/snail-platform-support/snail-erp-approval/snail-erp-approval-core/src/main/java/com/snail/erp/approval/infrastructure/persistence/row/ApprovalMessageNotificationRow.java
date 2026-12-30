package com.snail.erp.approval.infrastructure.persistence.row;

import java.time.LocalDateTime;

/** 站内通知分页查询行。 */
public class ApprovalMessageNotificationRow {

    public Long id;
    public String channel;
    public String type;
    public String title;
    public String content;
    public String refType;
    public String refId;
    public LocalDateTime readAt;
    public String status;
    public LocalDateTime sentAt;
    public LocalDateTime createdAt;
}
