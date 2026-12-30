package com.snail.erp.approval.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.framework.data.audit.NoAuditColumns;
import java.time.LocalDateTime;

/** 审批平台表 erp_approval_migration_record 的 MyBatis-Plus 持久化对象。 */
@NoAuditColumns
@TableName("erp_approval_migration_record")
public class MigrationRecordPo {

    @TableId(type = IdType.INPUT)

    public Long id;
    public Long tenantId;
    public Long instanceId;
    public Long fromDefinitionId;
    public Long toDefinitionId;
    public Integer fromVersion;
    public Integer toVersion;
    public String operatorId;
    public String reason;
    public String status;
    public String detailJson;
    public LocalDateTime createdAt;
}
