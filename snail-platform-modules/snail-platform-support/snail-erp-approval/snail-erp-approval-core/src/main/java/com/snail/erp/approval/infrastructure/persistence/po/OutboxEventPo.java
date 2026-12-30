package com.snail.erp.approval.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.framework.data.audit.NoAuditColumns;
import java.time.LocalDateTime;

/** 审批平台表 erp_approval_outbox_event 的 MyBatis-Plus 持久化对象。 */
@NoAuditColumns
@TableName("erp_approval_outbox_event")
public class OutboxEventPo {

    @TableId(type = IdType.INPUT)

    public Long id;
    public Long tenantId;
    public String eventId;
    public String eventType;
    public Integer eventVersion;
    public String aggregateType;
    public String aggregateId;
    public String payloadJson;
    public String status;
    public Integer retryCount;
    public LocalDateTime nextRetryAt;
    public String leaseOwner;
    public LocalDateTime leaseUntil;
    public String lastError;
    public LocalDateTime createdAt;
    public LocalDateTime sentAt;
}
