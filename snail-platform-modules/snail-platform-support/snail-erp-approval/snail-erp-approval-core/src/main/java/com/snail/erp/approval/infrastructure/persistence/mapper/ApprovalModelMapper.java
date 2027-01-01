package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.snail.erp.approval.infrastructure.persistence.po.ModelPo;
import com.snail.erp.approval.infrastructure.persistence.po.TemplatePo;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 审批模型表 Mapper。 */
@Mapper
public interface ApprovalModelMapper {

    @Select("<script>SELECT COUNT(*) FROM erp_approval_model WHERE tenant_id = #{tenantId} AND deleted = 0"
            + "<if test='keywordPattern != null'> AND (name LIKE #{keywordPattern} OR model_key LIKE #{keywordPattern})</if>"
            + "<if test='status != null'> AND status = #{status}</if></script>")
    Long countModels(@Param("tenantId") long tenantId, @Param("keywordPattern") String keywordPattern,
                     @Param("status") String status);

    @Select("<script>SELECT id, tenant_id, model_key, name, category, description, status, "
            + "current_definition_id, version_lock, created_by, created_at, updated_by, updated_at "
            + "FROM erp_approval_model WHERE tenant_id = #{tenantId} AND deleted = 0"
            + "<if test='keywordPattern != null'> AND (name LIKE #{keywordPattern} OR model_key LIKE #{keywordPattern})</if>"
            + "<if test='status != null'> AND status = #{status}</if>"
            + " ORDER BY updated_at DESC LIMIT #{limit} OFFSET #{offset}</script>")
    List<ModelPo> selectModelPage(@Param("tenantId") long tenantId, @Param("keywordPattern") String keywordPattern,
                                  @Param("status") String status, @Param("limit") int limit,
                                  @Param("offset") long offset);

    @Select("SELECT id, tenant_id, model_key, name, category, description, status, current_definition_id, "
            + "draft_bpmn_xml, draft_form_schema_json, form_schema_json, version_lock, created_by, created_at, "
            + "updated_by, updated_at FROM erp_approval_model WHERE id = #{id} AND tenant_id = #{tenantId} "
            + "AND deleted = 0")
    ModelPo selectModelDetail(@Param("id") long id, @Param("tenantId") long tenantId);

    /** 模板可来自全局租户（tenant_id = 0）或当前租户，需绕过租户自动改写并显式按租户过滤。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT bpmn_xml, form_schema_json, category FROM erp_approval_template "
            + "WHERE template_key = #{templateKey} AND tenant_id IN (0, #{tenantId}) "
            + "AND deleted = 0 AND status = 'ACTIVE' ORDER BY tenant_id DESC, version_no DESC LIMIT 1")
    TemplatePo selectActiveTemplate(@Param("tenantId") long tenantId, @Param("templateKey") String templateKey);

    /** 唯一性校验与原逻辑一致，包含已逻辑删除的记录。 */
    @Select("SELECT COUNT(*) FROM erp_approval_model WHERE tenant_id = #{tenantId} AND model_key = #{modelKey}")
    Long countByModelKey(@Param("tenantId") long tenantId, @Param("modelKey") String modelKey);

    @Insert("INSERT INTO erp_approval_model (id, tenant_id, model_key, name, category, description, status, "
            + "draft_bpmn_xml, draft_form_schema_json, version_lock, created_by, created_at, updated_by, updated_at, deleted) "
            + "VALUES (#{id}, #{tenantId}, #{modelKey}, #{name}, #{category,jdbcType=VARCHAR}, "
            + "#{description,jdbcType=VARCHAR}, 'DRAFT', #{draftBpmnXml,jdbcType=LONGVARCHAR}, "
            + "#{draftFormSchemaJson,jdbcType=LONGVARCHAR}, 0, #{createdBy,jdbcType=BIGINT}, "
            + "#{createdAt,jdbcType=TIMESTAMP}, #{updatedBy,jdbcType=BIGINT}, #{updatedAt,jdbcType=TIMESTAMP}, 0)")
    int insertModel(ModelPo model);

    @Update("<script>UPDATE erp_approval_model <set>"
            + "<if test='name != null'>name = #{name,jdbcType=VARCHAR},</if>"
            + "<if test='category != null'>category = #{category,jdbcType=VARCHAR},</if>"
            + "<if test='description != null'>description = #{description,jdbcType=VARCHAR},</if>"
            + "<if test='draftBpmnXml != null'>draft_bpmn_xml = #{draftBpmnXml,jdbcType=LONGVARCHAR},</if>"
            + "<if test='draftFormSchemaJson != null'>"
            + "draft_form_schema_json = #{draftFormSchemaJson,jdbcType=LONGVARCHAR},</if>"
            + "version_lock = version_lock + 1, updated_by = #{updatedBy,jdbcType=BIGINT}, "
            + "updated_at = #{updatedAt,jdbcType=TIMESTAMP}</set> "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND deleted = 0 AND version_lock = #{expectedVersion}"
            + "</script>")
    int updateDraft(@Param("id") long id, @Param("tenantId") long tenantId, @Param("name") String name,
                    @Param("category") String category, @Param("description") String description,
                    @Param("draftBpmnXml") String draftBpmnXml,
                    @Param("draftFormSchemaJson") String draftFormSchemaJson,
                    @Param("updatedBy") Long updatedBy, @Param("updatedAt") LocalDateTime updatedAt,
                    @Param("expectedVersion") long expectedVersion);

    @Update("UPDATE erp_approval_model SET current_definition_id = #{definitionId}, status = 'ACTIVE', "
            + "draft_bpmn_xml = #{draftBpmnXml,jdbcType=LONGVARCHAR}, "
            + "draft_form_schema_json = #{formSchemaJson,jdbcType=LONGVARCHAR}, "
            + "form_schema_json = #{formSchemaJson,jdbcType=LONGVARCHAR}, version_lock = version_lock + 1, "
            + "updated_by = #{updatedBy,jdbcType=BIGINT}, updated_at = #{updatedAt,jdbcType=TIMESTAMP} "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND deleted = 0")
    int updatePublished(@Param("id") long id, @Param("tenantId") long tenantId,
                        @Param("definitionId") long definitionId, @Param("draftBpmnXml") String draftBpmnXml,
                        @Param("formSchemaJson") String formSchemaJson, @Param("updatedBy") Long updatedBy,
                        @Param("updatedAt") LocalDateTime updatedAt);

    @Update("UPDATE erp_approval_model SET status = #{status}, version_lock = version_lock + 1, "
            + "updated_by = #{updatedBy,jdbcType=BIGINT}, updated_at = #{updatedAt,jdbcType=TIMESTAMP} "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND deleted = 0 AND current_definition_id IS NOT NULL")
    int updateStatus(@Param("id") long id, @Param("tenantId") long tenantId, @Param("status") String status,
                     @Param("updatedBy") Long updatedBy, @Param("updatedAt") LocalDateTime updatedAt);

    /** 逻辑删除模型（D-01 契约：置 deleted=1，详情/列表/版本不再可见）。 */
    @Update("UPDATE erp_approval_model SET deleted = 1, status = 'DISABLED', version_lock = version_lock + 1, "
            + "updated_by = #{updatedBy,jdbcType=BIGINT}, updated_at = #{updatedAt,jdbcType=TIMESTAMP} "
            + "WHERE id = #{id} AND tenant_id = #{tenantId} AND deleted = 0")
    int softDelete(@Param("id") long id, @Param("tenantId") long tenantId,
                   @Param("updatedBy") Long updatedBy, @Param("updatedAt") LocalDateTime updatedAt);
}
