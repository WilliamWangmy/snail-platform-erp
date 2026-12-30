package com.snail.erp.approval.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.framework.data.audit.NoAuditColumns;
import java.time.LocalDateTime;

/** 审批平台表 erp_approval_tenant_config 的 MyBatis-Plus 持久化对象。 */
@NoAuditColumns
@TableName("erp_approval_tenant_config")
public class TenantConfigPo {

    /** 租户 ID。 */
    @TableId(type = IdType.INPUT)
    public Long tenantId;

    public String timezone;
    public String notificationChannelsJson;
    public Integer rejectDefault;
    public Integer retentionDays;
    public String schemaMode;
    public LocalDateTime updatedAt;
}
