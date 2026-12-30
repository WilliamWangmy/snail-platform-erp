package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/** 自动流转在后台推进时使用的查询 Mapper，无租户上下文，统一显式按租户过滤。 */
@Mapper
public interface ApprovalAutomationMapper {

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(*) FROM erp_approval_adhoc_sign WHERE tenant_id = #{tenantId} "
            + "AND engine_task_id = #{taskId} AND status = 'PENDING'")
    Long countPendingAdhoc(@Param("tenantId") long tenantId, @Param("taskId") String taskId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT d.bpmn_xml FROM erp_approval_definition d "
            + "JOIN erp_approval_instance i ON i.definition_id = d.id "
            + "WHERE i.id = #{instanceId} AND i.tenant_id = #{tenantId} AND d.tenant_id = #{tenantId}")
    List<String> selectDefinitionBpmnXml(@Param("tenantId") long tenantId,
                                         @Param("instanceId") long instanceId);
}
