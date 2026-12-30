package com.snail.erp.approval.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.framework.data.audit.NoAuditColumns;
import java.time.LocalDateTime;

/** 审批平台表 erp_approval_remote_service 的 MyBatis-Plus 持久化对象。 */
@NoAuditColumns
@TableName("erp_approval_remote_service")
public class RemoteServicePo {

    @TableId(type = IdType.INPUT)

    public Long id;
    public Long tenantId;
    public String serviceKey;
    public String name;
    public String baseUrl;
    public String authType;
    public String secretRef;
    public Integer timeoutMs;
    public Integer enabled;
    public Long createdBy;
    public LocalDateTime createdAt;
    public Long updatedBy;
    public LocalDateTime updatedAt;
}
