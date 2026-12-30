package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.approval.infrastructure.persistence.po.AdminLogPo;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 审批管理端审计日志 Mapper；写入与读取均显式绑定可信租户。
 */
@Mapper
public interface ApprovalAdminAuditMapper extends BaseMapper<AdminLogPo> {

    /**
     * 写入一条管理端操作审计日志。
     *
     * @param log 审计日志持久化对象（含可信租户与操作人）
     * @return 插入行数
     */
    @Insert("INSERT INTO erp_approval_admin_log (id, tenant_id, operator_id, action, target_type, target_id, "
            + "detail_json, reason, created_at) VALUES (#{id}, #{tenantId}, #{operatorId}, #{action}, "
            + "#{targetType}, #{targetId}, #{detailJson,jdbcType=VARCHAR}, #{reason,jdbcType=VARCHAR}, #{createdAt})")
    @InterceptorIgnore(tenantLine = "true")
    int insertLog(AdminLogPo log);

    /**
     * 统计租户内符合条件的审计日志数量。
     *
     * @param tenantId 可信租户 ID
     * @param action 动作筛选，可为 null
     * @return 总数
     */
    @Select("<script>"
            + "SELECT COUNT(*) FROM erp_approval_admin_log WHERE tenant_id = #{tenantId}"
            + "<if test='action != null'> AND action = #{action}</if>"
            + "</script>")
    @InterceptorIgnore(tenantLine = "true")
    long countLogs(@Param("tenantId") long tenantId, @Param("action") String action);

    /**
     * 分页查询租户内审计日志。
     *
     * @param tenantId 可信租户 ID
     * @param action 动作筛选，可为 null
     * @param size 每页条数
     * @param offset 偏移量
     * @return 按创建时间倒序的审计日志
     */
    @Select("<script>"
            + "SELECT id, operator_id, action, target_type, target_id, detail_json, reason, created_at "
            + "FROM erp_approval_admin_log WHERE tenant_id = #{tenantId}"
            + "<if test='action != null'> AND action = #{action}</if>"
            + " ORDER BY created_at DESC LIMIT #{size} OFFSET #{offset}"
            + "</script>")
    @InterceptorIgnore(tenantLine = "true")
    List<AdminLogPo> selectLogs(@Param("tenantId") long tenantId,
                                @Param("action") String action,
                                @Param("size") int size,
                                @Param("offset") long offset);
}
