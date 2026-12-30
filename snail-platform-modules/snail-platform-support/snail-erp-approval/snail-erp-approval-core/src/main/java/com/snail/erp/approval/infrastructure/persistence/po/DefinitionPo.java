package com.snail.erp.approval.infrastructure.persistence.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.snail.platform.framework.data.audit.NoAuditColumns;
import java.time.LocalDateTime;

/** 审批平台表 erp_approval_definition 的 MyBatis-Plus 持久化对象。 */
@NoAuditColumns
@TableName("erp_approval_definition")
public class DefinitionPo {

    @TableId(type = IdType.INPUT)

    public Long id;
    public Long tenantId;
    public Long modelId;
    public String modelKey;
    public String processDefinitionId;
    public String flowableDeploymentId;
    public Integer versionNo;
    public String status;
    public String bpmnXml;
    public String formSchemaJson;
    public String xmlChecksum;
    public Long publishedBy;
    public LocalDateTime publishedAt;
    public LocalDateTime createdAt;
}
