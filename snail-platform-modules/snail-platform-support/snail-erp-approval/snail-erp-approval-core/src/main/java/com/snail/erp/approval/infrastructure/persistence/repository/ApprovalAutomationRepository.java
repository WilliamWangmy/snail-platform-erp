package com.snail.erp.approval.infrastructure.persistence.repository;

import com.snail.erp.approval.infrastructure.persistence.mapper.ApprovalAutomationMapper;
import java.util.List;
import org.springframework.stereotype.Component;

/** 自动流转数据访问入口，查询均带显式租户条件以支持无租户上下文的后台推进。 */
@Component
public class ApprovalAutomationRepository {

    private final ApprovalAutomationMapper mapper;

    public ApprovalAutomationRepository(ApprovalPersistence persistence) {
        this.mapper = persistence.mapper(ApprovalAutomationMapper.class);
    }

    /** 是否存在待处理的加签记录。 */
    public boolean hasPendingAdhoc(long tenantId, String taskId) {
        Long count = mapper.countPendingAdhoc(tenantId, taskId);
        return count != null && count > 0;
    }

    /** 读取实例所属流程定义的 BPMN XML，用于解析节点扩展属性。 */
    public List<String> definitionBpmnXml(long tenantId, long instanceId) {
        return mapper.selectDefinitionBpmnXml(tenantId, instanceId);
    }
}
