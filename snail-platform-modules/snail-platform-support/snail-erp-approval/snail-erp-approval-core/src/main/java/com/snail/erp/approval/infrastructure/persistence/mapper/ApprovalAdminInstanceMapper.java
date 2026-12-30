package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.approval.infrastructure.persistence.po.InstancePo;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 审批管理端实例查询 Mapper；所有语句显式绑定可信租户条件。
 */
@Mapper
public interface ApprovalAdminInstanceMapper extends BaseMapper<InstancePo> {

    /**
     * 统计租户内符合条件的实例数量。
     *
     * @param tenantId 可信租户 ID
     * @param status 实例状态，可为 null
     * @param keyword 已转义的模糊关键字，可为 null
     * @return 总数
     */
    @Select("<script>"
            + "SELECT COUNT(*) FROM erp_approval_instance WHERE tenant_id = #{tenantId}"
            + "<if test='status != null'> AND status = #{status}</if>"
            + "<if test='keyword != null'> AND (business_title LIKE #{keyword} OR business_key LIKE #{keyword} "
            + "OR business_type LIKE #{keyword})</if>"
            + "</script>")
    @InterceptorIgnore(tenantLine = "true")
    long countInstances(@Param("tenantId") long tenantId,
                        @Param("status") String status,
                        @Param("keyword") String keyword);

    /**
     * 分页查询租户内的实例管理字段。
     *
     * @param tenantId 可信租户 ID
     * @param status 实例状态，可为 null
     * @param keyword 已转义的模糊关键字，可为 null
     * @param size 每页条数
     * @param offset 偏移量
     * @return 实例列表
     */
    @Select("<script>"
            + "SELECT id, business_type, business_key, business_title, model_key, definition_id, "
            + "definition_version, process_instance_id, start_user_id, start_user_name, status, "
            + "status_reason, start_time, end_time, finish_action FROM erp_approval_instance "
            + "WHERE tenant_id = #{tenantId}"
            + "<if test='status != null'> AND status = #{status}</if>"
            + "<if test='keyword != null'> AND (business_title LIKE #{keyword} OR business_key LIKE #{keyword} "
            + "OR business_type LIKE #{keyword})</if>"
            + " ORDER BY start_time DESC LIMIT #{size} OFFSET #{offset}"
            + "</script>")
    @InterceptorIgnore(tenantLine = "true")
    List<InstancePo> selectInstances(@Param("tenantId") long tenantId,
                                     @Param("status") String status,
                                     @Param("keyword") String keyword,
                                     @Param("size") int size,
                                     @Param("offset") long offset);

    /**
     * 统计租户内运行中与已挂起的实例数量。
     *
     * @param tenantId 可信租户 ID
     * @return 活跃实例数
     */
    @Select("SELECT COUNT(*) FROM erp_approval_instance "
            + "WHERE tenant_id = #{tenantId} AND status IN ('RUNNING','SUSPENDED')")
    @InterceptorIgnore(tenantLine = "true")
    long countActive(@Param("tenantId") long tenantId);
}
