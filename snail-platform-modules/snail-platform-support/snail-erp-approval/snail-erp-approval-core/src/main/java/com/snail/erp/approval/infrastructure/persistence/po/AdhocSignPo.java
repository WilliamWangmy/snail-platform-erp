package com.snail.erp.approval.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.framework.data.audit.NoAuditColumns;
import java.time.LocalDateTime;

/** 审批平台表 erp_approval_adhoc_sign 的 MyBatis-Plus 持久化对象。 */
@NoAuditColumns
@TableName("erp_approval_adhoc_sign")
public class AdhocSignPo {

    @TableId(type = IdType.INPUT)

    public Long id;
    public Long tenantId;
    public Long instanceId;
    public String engineTaskId;
    public String nodeKey;
    public String signType;
    public String signerUserId;
    public String signerName;
    public String status;
    public String originalOperatorId;
    public String heldVariablesJson;
    public String comment;
    public String createdBy;
    public LocalDateTime createdAt;
    public LocalDateTime finishedAt;
}
