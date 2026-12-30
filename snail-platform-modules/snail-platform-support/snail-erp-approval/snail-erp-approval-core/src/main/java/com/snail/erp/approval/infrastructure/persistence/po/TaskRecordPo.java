package com.snail.erp.approval.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.framework.data.audit.NoAuditColumns;
import java.time.LocalDateTime;

/** 审批平台表 erp_approval_task_record 的 MyBatis-Plus 持久化对象。 */
@NoAuditColumns
@TableName("erp_approval_task_record")
public class TaskRecordPo {

    @TableId(type = IdType.INPUT)

    public Long id;
    public Long tenantId;
    public Long instanceId;
    public String taskId;
    public String taskDefKey;
    public String taskName;
    public String action;
    public String operatorId;
    public String operatorName;
    public String targetUserId;
    public String targetUserName;
    public String comment;
    public String variablesJson;
    public String attachmentsJson;
    public LocalDateTime occurrenceTime;
    public LocalDateTime createdAt;
}
