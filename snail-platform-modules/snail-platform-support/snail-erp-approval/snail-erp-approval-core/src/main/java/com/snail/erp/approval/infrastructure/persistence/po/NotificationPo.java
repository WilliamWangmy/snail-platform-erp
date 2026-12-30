package com.snail.erp.approval.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.framework.data.audit.NoAuditColumns;
import java.time.LocalDateTime;

/** 审批平台表 erp_approval_notification 的 MyBatis-Plus 持久化对象。 */
@NoAuditColumns
@TableName("erp_approval_notification")
public class NotificationPo {

    @TableId(type = IdType.INPUT)

    public Long id;
    public Long tenantId;
    public String userId;
    public String channel;
    public String type;
    public String title;
    public String content;
    public String refType;
    public String refId;
    public LocalDateTime readAt;
    public String status;
    public Integer retryCount;
    public LocalDateTime sentAt;
    public String dedupKey;
    public LocalDateTime createdAt;
}
