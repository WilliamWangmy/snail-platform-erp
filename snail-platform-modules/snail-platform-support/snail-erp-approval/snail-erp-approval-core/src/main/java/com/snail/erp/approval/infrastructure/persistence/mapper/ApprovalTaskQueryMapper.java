package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.snail.erp.approval.infrastructure.persistence.po.InstancePo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 任务办理所需的实例摘要、流程定义与未读计数查询 Mapper。
 * <p>所有查询显式按 tenant_id 过滤，忽略自动租户改写。</p>
 */
@Mapper
public interface ApprovalTaskQueryMapper {

    /** 统计当前用户发起的运行中实例数。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(*) FROM erp_approval_instance WHERE tenant_id = #{tenantId} "
            + "AND start_user_id = #{userId} AND status = 'RUNNING'")
    long countRunningStarted(@Param("tenantId") long tenantId, @Param("userId") String userId);

    /** 统计当前用户未读通知数。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(*) FROM erp_approval_notification WHERE tenant_id = #{tenantId} "
            + "AND user_id = #{userId} AND read_at IS NULL")
    long countUnreadNotifications(@Param("tenantId") long tenantId, @Param("userId") String userId);

    /** 统计当前用户未读抄送数。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(*) FROM erp_approval_cc WHERE tenant_id = #{tenantId} "
            + "AND user_id = #{userId} AND read_at IS NULL")
    long countUnreadCc(@Param("tenantId") long tenantId, @Param("userId") String userId);

    /** 按租户与引擎流程实例 ID 查询审批实例摘要。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id, business_type, business_key, business_title, model_key, definition_id, definition_version, "
            + "process_instance_id, start_user_id, start_user_name, status, status_reason, start_time, end_time "
            + "FROM erp_approval_instance WHERE tenant_id = #{tenantId} "
            + "AND process_instance_id = #{processInstanceId} LIMIT 1")
    InstancePo selectInstanceByProcess(@Param("tenantId") long tenantId,
                                       @Param("processInstanceId") String processInstanceId);

    /** 按租户与定义主键查询 BPMN XML。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT bpmn_xml FROM erp_approval_definition WHERE id = #{id} AND tenant_id = #{tenantId} LIMIT 1")
    String selectBpmnXml(@Param("tenantId") long tenantId, @Param("id") long id);
}
