package com.snail.erp.approval.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.framework.data.audit.NoAuditColumns;
import java.time.LocalDateTime;

/** 审批平台表 erp_approval_model 的 MyBatis-Plus 持久化对象。 */
@NoAuditColumns
@TableName("erp_approval_model")
public class ModelPo {

    @TableId(type = IdType.INPUT)

    public Long id;
    public Long tenantId;
    public String modelKey;
    public String name;
    public String category;
    public String description;
    public String status;
    public Long currentDefinitionId;
    public String draftBpmnXml;
    public String draftFormSchemaJson;
    public String formSchemaJson;
    public Integer versionLock;
    public Long createdBy;
    public LocalDateTime createdAt;
    public Long updatedBy;
    public LocalDateTime updatedAt;
    public Integer deleted;
}
