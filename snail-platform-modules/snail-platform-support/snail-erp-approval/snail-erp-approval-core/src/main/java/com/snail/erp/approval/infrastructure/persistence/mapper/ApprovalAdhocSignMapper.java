package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.approval.infrastructure.persistence.po.AdhocSignPo;
import java.time.LocalDateTime;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 审批加签计划 Mapper。
 * <p>所有语句显式携带 tenant_id 条件，忽略自动租户改写以避免依赖调用线程的安全上下文。</p>
 */
@Mapper
public interface ApprovalAdhocSignMapper extends BaseMapper<AdhocSignPo> {

    /** 暂存后加签原办理人的意见与变量。 */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_adhoc_sign SET held_variables_json = #{heldVariablesJson} "
            + "WHERE tenant_id = #{tenantId} AND engine_task_id = #{taskId} AND sign_type = 'AFTER' AND status = 'PENDING'")
    int holdAfterSigns(@Param("tenantId") long tenantId, @Param("taskId") String taskId,
                       @Param("heldVariablesJson") String heldVariablesJson);

    /** 按任务撤销全部未完成加签计划。 */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_adhoc_sign SET status = 'CANCELED', finished_at = #{finishedAt} "
            + "WHERE tenant_id = #{tenantId} AND engine_task_id = #{taskId} AND status = 'PENDING'")
    int cancelPending(@Param("tenantId") long tenantId, @Param("taskId") String taskId,
                      @Param("finishedAt") LocalDateTime finishedAt);

    /** 新增待处理加签计划。 */
    @InterceptorIgnore(tenantLine = "true")
    @Insert("INSERT INTO erp_approval_adhoc_sign (id, tenant_id, instance_id, engine_task_id, node_key, sign_type, "
            + "signer_user_id, signer_name, status, original_operator_id, comment, created_by, created_at) "
            + "VALUES (#{id}, #{tenantId}, #{instanceId}, #{taskId}, #{nodeKey}, #{signType}, #{signerUserId}, "
            + "#{signerName}, 'PENDING', #{originalOperatorId}, #{comment}, #{createdBy}, #{createdAt})")
    int insertSign(@Param("id") long id, @Param("tenantId") long tenantId, @Param("instanceId") long instanceId,
                   @Param("taskId") String taskId, @Param("nodeKey") String nodeKey, @Param("signType") String signType,
                   @Param("signerUserId") String signerUserId, @Param("signerName") String signerName,
                   @Param("originalOperatorId") String originalOperatorId, @Param("comment") String comment,
                   @Param("createdBy") String createdBy, @Param("createdAt") LocalDateTime createdAt);

    /** 按租户与主键查询减签所需计划信息。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id, instance_id, engine_task_id, sign_type, signer_user_id, original_operator_id, status "
            + "FROM erp_approval_adhoc_sign WHERE tenant_id = #{tenantId} AND id = #{id}")
    AdhocSignPo selectPlanById(@Param("tenantId") long tenantId, @Param("id") long id);

    /** 按租户、任务与加签人查询最早的待处理计划。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id, instance_id, engine_task_id, sign_type, signer_user_id, original_operator_id, status "
            + "FROM erp_approval_adhoc_sign WHERE tenant_id = #{tenantId} AND engine_task_id = #{taskId} "
            + "AND signer_user_id = #{signerUserId} AND status = 'PENDING' ORDER BY created_at LIMIT 1")
    AdhocSignPo selectPendingPlan(@Param("tenantId") long tenantId, @Param("taskId") String taskId,
                                  @Param("signerUserId") String signerUserId);

    /** 按计划主键撤销未完成加签。 */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_adhoc_sign SET status = 'CANCELED', finished_at = #{finishedAt} "
            + "WHERE id = #{id} AND tenant_id = #{tenantId}")
    int cancelById(@Param("tenantId") long tenantId, @Param("id") long id,
                   @Param("finishedAt") LocalDateTime finishedAt);

    /** 查询指定加签人在任务上最早的待处理计划（含暂存变量）。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id, original_operator_id, signer_user_id, sign_type, held_variables_json "
            + "FROM erp_approval_adhoc_sign WHERE tenant_id = #{tenantId} AND engine_task_id = #{taskId} "
            + "AND signer_user_id = #{signerUserId} AND status = 'PENDING' ORDER BY created_at LIMIT 1")
    AdhocSignPo selectPendingBySigner(@Param("tenantId") long tenantId, @Param("taskId") String taskId,
                                      @Param("signerUserId") String signerUserId);

    /** 查询任务上最早的待处理计划，可按加签类型过滤（含暂存变量）。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("<script>SELECT id, original_operator_id, signer_user_id, sign_type, held_variables_json "
            + "FROM erp_approval_adhoc_sign WHERE tenant_id = #{tenantId} AND engine_task_id = #{taskId} "
            + "AND status = 'PENDING'<if test='signType != null'> AND sign_type = #{signType}</if> "
            + "ORDER BY created_at LIMIT 1</script>")
    AdhocSignPo selectFirstPending(@Param("tenantId") long tenantId, @Param("taskId") String taskId,
                                   @Param("signType") String signType);

    /** 后加签通过：乐观条件更新待处理计划为已通过。 */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_adhoc_sign SET status = 'APPROVED', finished_at = #{finishedAt} "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND status = 'PENDING'")
    int approveAfter(@Param("tenantId") long tenantId, @Param("id") long id,
                     @Param("finishedAt") LocalDateTime finishedAt);

    /** 前加签通过：乐观条件更新待处理计划并写入意见与变量。 */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_adhoc_sign SET status = 'APPROVED', comment = #{comment}, "
            + "held_variables_json = #{heldVariablesJson}, finished_at = #{finishedAt} "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND status = 'PENDING'")
    int approveBefore(@Param("tenantId") long tenantId, @Param("id") long id, @Param("comment") String comment,
                      @Param("heldVariablesJson") String heldVariablesJson,
                      @Param("finishedAt") LocalDateTime finishedAt);
}
