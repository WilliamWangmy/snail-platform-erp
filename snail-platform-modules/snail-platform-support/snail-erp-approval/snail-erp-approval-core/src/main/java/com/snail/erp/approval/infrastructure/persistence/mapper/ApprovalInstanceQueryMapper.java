package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.snail.erp.approval.infrastructure.persistence.po.AdminLogPo;
import com.snail.erp.approval.infrastructure.persistence.po.CcPo;
import com.snail.erp.approval.infrastructure.persistence.po.MigrationRecordPo;
import com.snail.erp.approval.infrastructure.persistence.po.NotificationPo;
import com.snail.erp.approval.infrastructure.persistence.po.TaskRecordPo;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 审批实例关联台账查询 Mapper：审批轨迹、抄送、通知、访问参与判定、迁移与管理日志。
 *
 * <p>本 Mapper 会被无安全上下文的后台扫描任务复用，因此统一忽略自动租户改写，
 * 所有语句均显式携带 tenant_id 条件或写入调用方提供的租户值。
 */
@Mapper
public interface ApprovalInstanceQueryMapper {

    /**
     * 统计实例下指定操作人的动作台账数量。
     *
     * @param tenantId 租户 ID
     * @param instanceId 实例 ID
     * @param operatorId 操作人 ID
     * @return 数量
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(*) FROM erp_approval_task_record "
            + "WHERE tenant_id = #{tenantId} AND instance_id = #{instanceId} AND operator_id = #{operatorId}")
    long countParticipant(@Param("tenantId") long tenantId, @Param("instanceId") long instanceId,
                          @Param("operatorId") String operatorId);

    /**
     * 统计实例下指定抄送人的记录数量。
     *
     * @param tenantId 租户 ID
     * @param instanceId 实例 ID
     * @param userId 用户 ID
     * @return 数量
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(*) FROM erp_approval_cc "
            + "WHERE tenant_id = #{tenantId} AND instance_id = #{instanceId} AND user_id = #{userId}")
    long countCcUser(@Param("tenantId") long tenantId, @Param("instanceId") long instanceId,
                     @Param("userId") String userId);

    /**
     * 查询实例动作台账，按创建时间与主键升序。
     *
     * @param tenantId 租户 ID
     * @param instanceId 实例 ID
     * @return 动作台账列表
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id, task_id, task_def_key, task_name, action, operator_id, operator_name, target_user_id, "
            + "target_user_name, comment, occurrence_time, created_at FROM erp_approval_task_record "
            + "WHERE tenant_id = #{tenantId} AND instance_id = #{instanceId} ORDER BY created_at ASC, id ASC")
    List<TaskRecordPo> selectRecords(@Param("tenantId") long tenantId, @Param("instanceId") long instanceId);

    /**
     * 写入动作台账。
     *
     * @param record 台账持久化对象
     * @return 影响行数
     */
    @InterceptorIgnore(tenantLine = "true")
    @Insert("INSERT INTO erp_approval_task_record (id, tenant_id, instance_id, task_id, task_def_key, task_name, "
            + "action, operator_id, operator_name, target_user_id, target_user_name, comment, variables_json, "
            + "occurrence_time, created_at) VALUES (#{id}, #{tenantId}, #{instanceId}, #{taskId}, #{taskDefKey}, "
            + "#{taskName}, #{action}, #{operatorId}, #{operatorName}, #{targetUserId}, #{targetUserName}, #{comment}, "
            + "#{variablesJson}, #{occurrenceTime}, #{createdAt})")
    int insertTaskRecord(TaskRecordPo record);

    /**
     * 查询实例抄送记录，按创建时间升序。
     *
     * @param tenantId 租户 ID
     * @param instanceId 实例 ID
     * @return 抄送列表
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id, user_id, user_name, read_at, created_at FROM erp_approval_cc "
            + "WHERE tenant_id = #{tenantId} AND instance_id = #{instanceId} ORDER BY created_at")
    List<CcPo> selectCc(@Param("tenantId") long tenantId, @Param("instanceId") long instanceId);

    /**
     * 查询实例关联的站内通知，按创建时间倒序。
     *
     * @param tenantId 租户 ID
     * @param refId 关联对象 ID（实例 ID 字符串）
     * @return 通知列表
     */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id, channel, type, title, content, read_at, status, created_at FROM erp_approval_notification "
            + "WHERE tenant_id = #{tenantId} AND ref_type = 'INSTANCE' AND ref_id = #{refId} ORDER BY created_at DESC")
    List<NotificationPo> selectInstanceNotifications(@Param("tenantId") long tenantId, @Param("refId") String refId);

    /**
     * 写入管理动作审计日志。
     *
     * @param log 管理日志持久化对象
     * @return 影响行数
     */
    @InterceptorIgnore(tenantLine = "true")
    @Insert("INSERT INTO erp_approval_admin_log (id, tenant_id, operator_id, action, target_type, target_id, "
            + "detail_json, created_at) VALUES (#{id}, #{tenantId}, #{operatorId}, #{action}, #{targetType}, "
            + "#{targetId}, #{detailJson}, #{createdAt})")
    int insertAdminLog(AdminLogPo log);

    /**
     * 写入迁移记录（初始状态 EXECUTING）。
     *
     * @param record 迁移记录持久化对象
     * @return 影响行数
     */
    @InterceptorIgnore(tenantLine = "true")
    @Insert("INSERT INTO erp_approval_migration_record (id, tenant_id, instance_id, from_definition_id, "
            + "to_definition_id, from_version, to_version, operator_id, reason, status, detail_json, created_at) "
            + "VALUES (#{id}, #{tenantId}, #{instanceId}, #{fromDefinitionId}, #{toDefinitionId}, #{fromVersion}, "
            + "#{toVersion}, #{operatorId}, #{reason}, 'EXECUTING', #{detailJson}, #{createdAt})")
    int insertMigrationRecord(MigrationRecordPo record);

    /**
     * 将迁移记录标记为 MIGRATED 并更新详情。
     *
     * @param tenantId 租户 ID
     * @param id 迁移记录 ID
     * @param detailJson 详情 JSON
     * @return 影响行数
     */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_migration_record SET status = 'MIGRATED', detail_json = #{detailJson} "
            + "WHERE id = #{id} AND tenant_id = #{tenantId}")
    int markMigrationMigrated(@Param("tenantId") long tenantId, @Param("id") long id,
                              @Param("detailJson") String detailJson);
}
