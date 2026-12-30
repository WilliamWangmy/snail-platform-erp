package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.approval.infrastructure.persistence.po.DefinitionPo;
import com.snail.erp.approval.infrastructure.persistence.po.InstancePo;
import com.snail.erp.approval.infrastructure.persistence.po.ModelPo;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 审批实例、流程模型与发布定义 Mapper。
 *
 * <p>本 Mapper 的调用方包含无安全上下文的后台扫描任务，且流程定义允许 tenant_id=0 的系统数据，
 * 因此统一忽略自动租户改写，所有语句均显式携带 tenant_id 条件或写入可信租户值，租户隔离由显式谓词保证。
 */
@Mapper
public interface ApprovalInstanceMapper extends BaseMapper<InstancePo> {

    /** 实例完整列清单。 */
    String INSTANCE_COLUMNS = "id, tenant_id, business_type, business_key, active_key, business_title, model_key, "
            + "definition_id, definition_version, process_instance_id, start_user_id, start_user_name, status, "
            + "status_reason, start_time, end_time, finish_action, variables_snapshot_json, subject_snapshot_json, "
            + "form_data_json, idempotency_key, created_at, updated_at";

    /**
     * 按租户与主键查询实例。
     *
     * @param tenantId 租户 ID
     * @param id 实例 ID
     * @return 实例或 null
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT " + INSTANCE_COLUMNS + " FROM erp_approval_instance "
            + "WHERE tenant_id = #{tenantId} AND id = #{id} LIMIT 1")
    InstancePo selectInstance(@Param("tenantId") long tenantId, @Param("id") long id);

    /**
     * 按租户与幂等键查询实例摘要。
     *
     * @param tenantId 租户 ID
     * @param idempotencyKey 幂等键
     * @return 含 id、process_instance_id、status 的实例或 null
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id, process_instance_id, status FROM erp_approval_instance "
            + "WHERE tenant_id = #{tenantId} AND idempotency_key = #{idempotencyKey} LIMIT 1")
    InstancePo selectByIdempotencyKey(@Param("tenantId") long tenantId,
                                      @Param("idempotencyKey") String idempotencyKey);

    /**
     * 按租户、业务类型与运行中防重键查询实例摘要。
     *
     * @param tenantId 租户 ID
     * @param businessType 业务类型
     * @param activeKey 运行中防重键（业务键）
     * @return 含 id、process_instance_id、status 的实例或 null
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id, process_instance_id, status FROM erp_approval_instance "
            + "WHERE tenant_id = #{tenantId} AND business_type = #{businessType} AND active_key = #{activeKey} LIMIT 1")
    InstancePo selectByActiveKey(@Param("tenantId") long tenantId, @Param("businessType") String businessType,
                                 @Param("activeKey") String activeKey);

    /**
     * 统计当前用户发起的实例数量。
     *
     * @param tenantId 租户 ID
     * @param startUserId 发起人 ID
     * @param status 状态过滤，可为 null
     * @return 数量
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("<script>SELECT COUNT(*) FROM erp_approval_instance "
            + "WHERE tenant_id = #{tenantId} AND start_user_id = #{startUserId}"
            + "<if test='status != null'> AND status = #{status}</if></script>")
    long countStarted(@Param("tenantId") long tenantId, @Param("startUserId") String startUserId,
                      @Param("status") String status);

    /**
     * 分页查询当前用户发起的实例，按开始时间倒序。
     *
     * @param tenantId 租户 ID
     * @param startUserId 发起人 ID
     * @param status 状态过滤，可为 null
     * @param limit 每页条数
     * @param offset 偏移量
     * @return 实例列表
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("<script>SELECT " + INSTANCE_COLUMNS + " FROM erp_approval_instance "
            + "WHERE tenant_id = #{tenantId} AND start_user_id = #{startUserId}"
            + "<if test='status != null'> AND status = #{status}</if> "
            + "ORDER BY start_time DESC LIMIT #{limit} OFFSET #{offset}</script>")
    List<InstancePo> selectStarted(@Param("tenantId") long tenantId, @Param("startUserId") String startUserId,
                                   @Param("status") String status, @Param("limit") int limit,
                                   @Param("offset") int offset);

    /**
     * 按租户与模型键查询未删除的流程模型。
     *
     * @param tenantId 租户 ID
     * @param modelKey 模型键
     * @return 模型或 null
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id, model_key, name, status, current_definition_id, form_schema_json FROM erp_approval_model "
            + "WHERE tenant_id = #{tenantId} AND model_key = #{modelKey} AND deleted = 0 LIMIT 1")
    ModelPo selectModelByKey(@Param("tenantId") long tenantId, @Param("modelKey") String modelKey);

    /**
     * 按租户与主键查询发布定义。
     *
     * @param tenantId 租户 ID
     * @param id 定义 ID
     * @return 定义或 null
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id, model_id, model_key, process_definition_id, flowable_deployment_id, version_no, status, "
            + "bpmn_xml, form_schema_json FROM erp_approval_definition "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} LIMIT 1")
    DefinitionPo selectDefinition(@Param("tenantId") long tenantId, @Param("id") long id);

    /**
     * 查询轨迹所需的定义 BPMN 与流程定义 ID。
     *
     * @param tenantId 租户 ID
     * @param id 定义 ID
     * @return 仅含 bpmn_xml、process_definition_id 的定义或 null
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT bpmn_xml, process_definition_id FROM erp_approval_definition "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} LIMIT 1")
    DefinitionPo selectDefinitionForTrace(@Param("tenantId") long tenantId, @Param("id") long id);

    /**
     * 查询详情所需的定义 BPMN 与表单结构。
     *
     * @param tenantId 租户 ID
     * @param id 定义 ID
     * @return 仅含 bpmn_xml、form_schema_json 的定义或 null
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT bpmn_xml, form_schema_json FROM erp_approval_definition "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} LIMIT 1")
    DefinitionPo selectDefinitionForDetail(@Param("tenantId") long tenantId, @Param("id") long id);

    /**
     * 插入运行中实例。
     *
     * @param instance 实例持久化对象
     * @return 影响行数
     */
    @InterceptorIgnore(tenantLine = "true")
    @Insert("INSERT INTO erp_approval_instance (id, tenant_id, business_type, business_key, active_key, "
            + "business_title, model_key, definition_id, definition_version, start_user_id, start_user_name, status, "
            + "start_time, variables_snapshot_json, subject_snapshot_json, form_data_json, idempotency_key, created_at, "
            + "updated_at) VALUES (#{id}, #{tenantId}, #{businessType}, #{businessKey}, #{activeKey}, #{businessTitle}, "
            + "#{modelKey}, #{definitionId}, #{definitionVersion}, #{startUserId}, #{startUserName}, 'RUNNING', "
            + "#{startTime}, #{variablesSnapshotJson}, #{subjectSnapshotJson}, #{formDataJson}, #{idempotencyKey}, "
            + "#{createdAt}, #{updatedAt})")
    int insertInstance(InstancePo instance);

    /**
     * 回写引擎流程实例 ID。
     *
     * @param tenantId 租户 ID
     * @param id 实例 ID
     * @param processInstanceId 引擎流程实例 ID
     * @param updatedAt 更新时间
     * @return 影响行数
     */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_instance SET process_instance_id = #{processInstanceId}, updated_at = #{updatedAt} "
            + "WHERE id = #{id} AND tenant_id = #{tenantId}")
    int updateProcessInstanceId(@Param("tenantId") long tenantId, @Param("id") long id,
                                @Param("processInstanceId") String processInstanceId,
                                @Param("updatedAt") LocalDateTime updatedAt);

    /**
     * 迁移运行中实例的定义指针。
     *
     * @param tenantId 租户 ID
     * @param id 实例 ID
     * @param definitionId 目标定义 ID
     * @param definitionVersion 目标版本号
     * @param updatedAt 更新时间
     * @return 影响行数
     */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_instance SET definition_id = #{definitionId}, "
            + "definition_version = #{definitionVersion}, updated_at = #{updatedAt} "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND status = 'RUNNING'")
    int updateDefinitionForMigration(@Param("tenantId") long tenantId, @Param("id") long id,
                                     @Param("definitionId") long definitionId,
                                     @Param("definitionVersion") int definitionVersion,
                                     @Param("updatedAt") LocalDateTime updatedAt);

    /**
     * 结束运行中实例（CAS 条件更新）。
     *
     * @param tenantId 租户 ID
     * @param id 实例 ID
     * @param status 终态
     * @param finishAction 结束动作
     * @param statusReason 状态原因
     * @param endTime 结束时间
     * @param updatedAt 更新时间
     * @return 影响行数
     */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_instance SET status = #{status}, active_key = NULL, end_time = #{endTime}, "
            + "finish_action = #{finishAction}, status_reason = #{statusReason}, updated_at = #{updatedAt} "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND status = 'RUNNING'")
    int finalizeInstance(@Param("tenantId") long tenantId, @Param("id") long id, @Param("status") String status,
                         @Param("finishAction") String finishAction, @Param("statusReason") String statusReason,
                         @Param("endTime") LocalDateTime endTime, @Param("updatedAt") LocalDateTime updatedAt);
}
