package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.snail.erp.approval.infrastructure.persistence.po.TemplatePo;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 审批模板持久层：显式租户条件并绕过租户拦截器，以兼容租户模板与 tenant_id=0 系统模板。 */
@Mapper
public interface ApprovalSmallTemplateMapper {

    /** 查询租户可见（含系统）的启用模板，按租户倒序、ID 正序。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("<script>"
            + "SELECT id, tenant_id, template_key, name, category, description, status, version_no, created_at "
            + "FROM erp_approval_template "
            + "WHERE deleted = 0 AND status = 'ACTIVE' AND tenant_id IN (0, #{tenantId}) "
            + "<if test='category != null'> AND category = #{category}</if> "
            + "<if test='keywordPattern != null'> AND (name LIKE #{keywordPattern} OR template_key LIKE #{keywordPattern})</if> "
            + "ORDER BY tenant_id DESC, id ASC"
            + "</script>")
    List<TemplatePo> selectActive(@Param("tenantId") long tenantId, @Param("category") String category,
                                  @Param("keywordPattern") String keywordPattern);

    /** 查询租户可读（含系统）的单个模板详情。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id, tenant_id, template_key, name, category, description, bpmn_xml, form_schema_json, status, version_no "
            + "FROM erp_approval_template WHERE id = #{id} AND deleted = 0 AND tenant_id IN (0, #{tenantId})")
    TemplatePo selectDetail(@Param("id") long id, @Param("tenantId") long tenantId);

    /** 统计租户内同键模板数量（与迁移前一致，包含已删除记录）。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(*) FROM erp_approval_template WHERE tenant_id = #{tenantId} AND template_key = #{templateKey}")
    Long countByKey(@Param("tenantId") long tenantId, @Param("templateKey") String templateKey);

    /** 写入租户模板。 */
    @InterceptorIgnore(tenantLine = "true")
    @Insert("INSERT INTO erp_approval_template (id, tenant_id, template_key, name, category, description, bpmn_xml, "
            + "form_schema_json, status, version_no, created_by, created_at, updated_by, updated_at, deleted) "
            + "VALUES (#{id}, #{tenantId}, #{templateKey}, #{name}, #{category,jdbcType=VARCHAR}, #{description,jdbcType=VARCHAR}, "
            + "#{bpmnXml,jdbcType=VARCHAR}, #{formSchemaJson,jdbcType=VARCHAR}, 'ACTIVE', 1, #{createdBy,jdbcType=BIGINT}, "
            + "#{createdAt}, #{updatedBy,jdbcType=BIGINT}, #{updatedAt}, 0)")
    int insertTemplate(TemplatePo po);

    /** 写入系统模板（tenant_id 固定为 0）。 */
    @InterceptorIgnore(tenantLine = "true")
    @Insert("INSERT INTO erp_approval_template (id, tenant_id, template_key, name, category, description, bpmn_xml, "
            + "status, version_no, created_at, updated_at, deleted) "
            + "VALUES (#{id}, 0, #{templateKey}, #{name}, #{category,jdbcType=VARCHAR}, #{description,jdbcType=VARCHAR}, "
            + "#{bpmnXml,jdbcType=VARCHAR}, 'ACTIVE', 1, #{createdAt}, #{updatedAt}, 0)")
    int insertSystemTemplate(TemplatePo po);

    /** 软删除租户模板；系统模板因 tenant_id 条件不会被命中。 */
    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE erp_approval_template SET deleted = 1, updated_by = #{updatedBy,jdbcType=BIGINT}, updated_at = #{updatedAt} "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND deleted = 0")
    int softDelete(@Param("id") long id, @Param("tenantId") long tenantId,
                   @Param("updatedBy") Long updatedBy, @Param("updatedAt") LocalDateTime updatedAt);
}
