package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.approval.infrastructure.persistence.po.TaskRecordPo;
import com.snail.erp.approval.infrastructure.persistence.row.ApprovalTaskDoneRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 审批任务台账 Mapper。
 * <p>服务层事务均由审批模块可信租户上下文驱动，本 Mapper 统一忽略自动租户改写，
 * 所有查询均显式携带 tenant_id 条件并由调用方传入已校验的租户 ID。</p>
 */
@Mapper
public interface ApprovalTaskMapper extends BaseMapper<TaskRecordPo> {

    /** 统计当前用户已办任务总数，可按业务标题或任务名称模糊过滤。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("<script>SELECT COUNT(*) FROM erp_approval_task_record r JOIN erp_approval_instance i "
            + "ON i.id = r.instance_id AND i.tenant_id = r.tenant_id "
            + "WHERE r.tenant_id = #{tenantId} AND r.operator_id = #{operatorId} "
            + "AND r.action IN ('APPROVE','REJECT','RETURN','TRANSFER','DELEGATE','ADD_SIGN','ADHOC_APPROVE','RESOLVE')"
            + "<if test='keyword != null'> AND (i.business_title LIKE CONCAT('%', #{keyword}, '%') "
            + "OR r.task_name LIKE CONCAT('%', #{keyword}, '%'))</if></script>")
    long countDone(@Param("tenantId") long tenantId, @Param("operatorId") String operatorId,
                   @Param("keyword") String keyword);

    /** 分页查询当前用户已办任务，按发生时间倒序。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("<script>SELECT r.id, r.instance_id, i.business_title, i.business_type, i.business_key, "
            + "i.status AS instance_status, r.task_id, r.task_name, r.action, r.comment, r.target_user_id, "
            + "r.target_user_name, r.occurrence_time, r.created_at "
            + "FROM erp_approval_task_record r JOIN erp_approval_instance i "
            + "ON i.id = r.instance_id AND i.tenant_id = r.tenant_id "
            + "WHERE r.tenant_id = #{tenantId} AND r.operator_id = #{operatorId} "
            + "AND r.action IN ('APPROVE','REJECT','RETURN','TRANSFER','DELEGATE','ADD_SIGN','ADHOC_APPROVE','RESOLVE')"
            + "<if test='keyword != null'> AND (i.business_title LIKE CONCAT('%', #{keyword}, '%') "
            + "OR r.task_name LIKE CONCAT('%', #{keyword}, '%'))</if> "
            + "ORDER BY r.occurrence_time DESC LIMIT #{limit} OFFSET #{offset}</script>")
    List<ApprovalTaskDoneRow> selectDone(@Param("tenantId") long tenantId, @Param("operatorId") String operatorId,
                                         @Param("keyword") String keyword, @Param("limit") int limit,
                                         @Param("offset") int offset);

    /** 统计已办角标数量（不含加签与后加签代办动作）。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(*) FROM erp_approval_task_record WHERE tenant_id = #{tenantId} AND operator_id = #{operatorId} "
            + "AND action IN ('APPROVE','REJECT','RETURN','TRANSFER','DELEGATE','RESOLVE')")
    long countDoneBadge(@Param("tenantId") long tenantId, @Param("operatorId") String operatorId);

    /** 查询任务台账中带意见的记录，按创建时间升序。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id, action, operator_id, operator_name, comment, occurrence_time FROM erp_approval_task_record "
            + "WHERE tenant_id = #{tenantId} AND task_id = #{taskId} AND comment IS NOT NULL ORDER BY created_at ASC")
    List<TaskRecordPo> selectComments(@Param("tenantId") long tenantId, @Param("taskId") String taskId);
}
