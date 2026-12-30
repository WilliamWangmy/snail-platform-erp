package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.snail.erp.approval.infrastructure.persistence.po.InstancePo;
import java.sql.Timestamp;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 超时扫描持久层：后台线程无租户上下文，全部显式指定租户并绕过租户拦截器。 */
@Mapper
public interface ApprovalSmallTimeoutMapper {

    /** 查询运行中的流程实例（跨租户扫描，最多 500 条）。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id, tenant_id, process_instance_id, start_user_id FROM erp_approval_instance "
            + "WHERE status = 'RUNNING' AND process_instance_id IS NOT NULL ORDER BY updated_at LIMIT 500")
    List<InstancePo> selectRunning();

    /** 统计任务待处理的加签数量。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(*) FROM erp_approval_adhoc_sign "
            + "WHERE tenant_id = #{tenantId} AND engine_task_id = #{taskId} AND status = 'PENDING'")
    Long countPendingAdhoc(@Param("tenantId") long tenantId, @Param("taskId") String taskId);

    /** 统计任务指定动作的超时处理记录数量。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(*) FROM erp_approval_task_record "
            + "WHERE tenant_id = #{tenantId} AND task_id = #{taskId} AND action = #{action}")
    Long countTaskRecords(@Param("tenantId") long tenantId, @Param("taskId") String taskId,
                          @Param("action") String action);

    /** 查询任务指定动作最近一次处理时间。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT MAX(created_at) FROM erp_approval_task_record "
            + "WHERE tenant_id = #{tenantId} AND task_id = #{taskId} AND action = #{action}")
    Timestamp maxRecordTime(@Param("tenantId") long tenantId, @Param("taskId") String taskId,
                            @Param("action") String action);

    /** 回填超时升级记录的目标处理人。 */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_task_record SET target_user_id = #{targetUserId}, target_user_name = #{targetUserName} "
            + "WHERE tenant_id = #{tenantId} AND task_id = #{taskId} AND action = 'TIMEOUT_ESCALATE' AND target_user_id IS NULL")
    int updateEscalateTarget(@Param("tenantId") long tenantId, @Param("taskId") String taskId,
                             @Param("targetUserId") String targetUserId, @Param("targetUserName") String targetUserName);
}
