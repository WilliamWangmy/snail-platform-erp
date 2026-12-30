package com.snail.erp.approval.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.framework.data.audit.NoAuditColumns;
import java.time.LocalDateTime;

/** 审批平台表 erp_approval_instance 的 MyBatis-Plus 持久化对象。 */
@NoAuditColumns
@TableName("erp_approval_instance")
public class InstancePo {

    @TableId(type = IdType.INPUT)

    public Long id;
    public Long tenantId;
    public String businessType;
    public String businessKey;
    public String activeKey;
    public String businessTitle;
    public String modelKey;
    public Long definitionId;
    public Integer definitionVersion;
    public String processInstanceId;
    public String startUserId;
    public String startUserName;
    public String status;
    public String statusReason;
    public LocalDateTime startTime;
    public LocalDateTime endTime;
    public String finishAction;
    public String variablesSnapshotJson;
    public String subjectSnapshotJson;
    public String formDataJson;
    public String idempotencyKey;
    public LocalDateTime createdAt;
    public LocalDateTime updatedAt;
}
