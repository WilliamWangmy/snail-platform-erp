package com.snail.erp.approval.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.framework.data.audit.NoAuditColumns;
import java.time.LocalDateTime;

/** 审批平台表 erp_approval_idempotent_command 的 MyBatis-Plus 持久化对象。 */
@NoAuditColumns
@TableName("erp_approval_idempotent_command")
public class IdempotentCommandPo {

    @TableId(type = IdType.INPUT)

    public Long id;
    public Long tenantId;
    public String idempotencyKey;
    public String commandType;
    public String requestHash;
    public String resultRef;
    public String status;
    public LocalDateTime expiresAt;
    public LocalDateTime createdAt;
}
