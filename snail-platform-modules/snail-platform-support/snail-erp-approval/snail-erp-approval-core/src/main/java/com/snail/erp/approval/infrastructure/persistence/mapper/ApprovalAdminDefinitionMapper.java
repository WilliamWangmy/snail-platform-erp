package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.approval.infrastructure.persistence.po.DefinitionPo;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 审批管理端流程定义 Mapper；所有语句显式绑定可信租户条件。
 */
@Mapper
public interface ApprovalAdminDefinitionMapper extends BaseMapper<DefinitionPo> {

    /** 流程定义分页查询的联表行，字段与旧查询列一一对应。 */
    class DefinitionRow {
        public Long id;
        public Long modelId;
        public String modelKey;
        public String name;
        public String processDefinitionId;
        public Integer versionNo;
        public String status;
        public Long publishedBy;
        public LocalDateTime publishedAt;
        public LocalDateTime createdAt;
    }

    /**
     * 统计租户内符合条件的流程定义数量。
     *
     * @param tenantId 可信租户 ID
     * @param keyword 已转义的模糊关键字，可为 null
     * @param status 定义状态，可为 null
     * @return 总数
     */
    @Select("<script>"
            + "SELECT COUNT(*) FROM erp_approval_definition d "
            + "LEFT JOIN erp_approval_model m ON m.id = d.model_id AND m.tenant_id = d.tenant_id "
            + "WHERE d.tenant_id = #{tenantId}"
            + "<if test='keyword != null'> AND (d.model_key LIKE #{keyword} OR m.name LIKE #{keyword})</if>"
            + "<if test='status != null'> AND d.status = #{status}</if>"
            + "</script>")
    @InterceptorIgnore(tenantLine = "true")
    long countDefinitions(@Param("tenantId") long tenantId,
                          @Param("keyword") String keyword,
                          @Param("status") String status);

    /**
     * 分页查询租户内流程定义并关联模型名称。
     *
     * @param tenantId 可信租户 ID
     * @param keyword 已转义的模糊关键字，可为 null
     * @param status 定义状态，可为 null
     * @param size 每页条数
     * @param offset 偏移量
     * @return 定义联表行列表
     */
    @Select("<script>"
            + "SELECT d.id, d.model_id, d.model_key, m.name, d.process_definition_id, d.version_no, d.status, "
            + "d.published_by, d.published_at, d.created_at FROM erp_approval_definition d "
            + "LEFT JOIN erp_approval_model m ON m.id = d.model_id AND m.tenant_id = d.tenant_id "
            + "WHERE d.tenant_id = #{tenantId}"
            + "<if test='keyword != null'> AND (d.model_key LIKE #{keyword} OR m.name LIKE #{keyword})</if>"
            + "<if test='status != null'> AND d.status = #{status}</if>"
            + " ORDER BY d.created_at DESC LIMIT #{size} OFFSET #{offset}"
            + "</script>")
    @InterceptorIgnore(tenantLine = "true")
    List<DefinitionRow> selectDefinitions(@Param("tenantId") long tenantId,
                                          @Param("keyword") String keyword,
                                          @Param("status") String status,
                                          @Param("size") int size,
                                          @Param("offset") long offset);

    /**
     * 按主键与租户查询流程定义。
     *
     * @param tenantId 可信租户 ID
     * @param id 定义主键
     * @return 流程定义或 null
     */
    @Select("SELECT * FROM erp_approval_definition WHERE id = #{id} AND tenant_id = #{tenantId}")
    @InterceptorIgnore(tenantLine = "true")
    DefinitionPo selectByIdAndTenant(@Param("tenantId") long tenantId, @Param("id") long id);

    /**
     * 按主键与租户更新流程定义状态。
     *
     * @param tenantId 可信租户 ID
     * @param id 定义主键
     * @param status 目标状态
     * @return 更新行数
     */
    @Update("UPDATE erp_approval_definition SET status = #{status} WHERE id = #{id} AND tenant_id = #{tenantId}")
    @InterceptorIgnore(tenantLine = "true")
    int updateStatus(@Param("tenantId") long tenantId, @Param("id") long id, @Param("status") String status);
}
