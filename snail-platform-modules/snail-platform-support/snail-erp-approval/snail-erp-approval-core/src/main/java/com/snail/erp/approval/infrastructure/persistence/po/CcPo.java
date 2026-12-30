package com.snail.erp.approval.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.framework.data.audit.NoAuditColumns;
import java.time.LocalDateTime;

/** 审批平台表 erp_approval_cc 的 MyBatis-Plus 持久化对象。 */
@NoAuditColumns
@TableName("erp_approval_cc")
public class CcPo {

    @TableId(type = IdType.INPUT)

    public Long id;
    public Long tenantId;
    public Long instanceId;
    public String userId;
    public String userName;
    public String nodeKey;
    public LocalDateTime readAt;
    public LocalDateTime createdAt;
}
