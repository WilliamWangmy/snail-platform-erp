package com.snail.erp.approval.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.framework.data.audit.NoAuditColumns;
import java.time.LocalDateTime;

/** 审批平台表 erp_approval_admin_log 的 MyBatis-Plus 持久化对象。 */
@NoAuditColumns
@TableName("erp_approval_admin_log")
public class AdminLogPo {

    @TableId(type = IdType.INPUT)

    public Long id;
    public Long tenantId;
    public String operatorId;
    public String action;
    public String targetType;
    public String targetId;
    public String detailJson;
    public String reason;
    public LocalDateTime createdAt;
}
