package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.snail.erp.approval.infrastructure.persistence.po.DefinitionPo;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/** 审批模型发布定义表 Mapper。 */
@Mapper
public interface ApprovalDefinitionMapper {

    @Select("SELECT COALESCE(MAX(version_no), 0) FROM erp_approval_definition "
            + "WHERE tenant_id = #{tenantId} AND model_id = #{modelId}")
    Integer selectMaxVersion(@Param("tenantId") long tenantId, @Param("modelId") long modelId);

    @Insert("INSERT INTO erp_approval_definition (id, tenant_id, model_id, model_key, process_definition_id, "
            + "flowable_deployment_id, version_no, status, bpmn_xml, form_schema_json, xml_checksum, published_by, "
            + "published_at, created_at) VALUES (#{id}, #{tenantId}, #{modelId}, #{modelKey}, "
            + "#{processDefinitionId,jdbcType=VARCHAR}, #{flowableDeploymentId,jdbcType=VARCHAR}, #{versionNo}, "
            + "'ACTIVE', #{bpmnXml,jdbcType=LONGVARCHAR}, #{formSchemaJson,jdbcType=LONGVARCHAR}, #{xmlChecksum}, "
            + "#{publishedBy,jdbcType=BIGINT}, #{publishedAt,jdbcType=TIMESTAMP}, #{createdAt,jdbcType=TIMESTAMP})")
    int insertDefinition(DefinitionPo definition);

    @Select("SELECT id, version_no, status, process_definition_id, xml_checksum, published_by, published_at, "
            + "created_at FROM erp_approval_definition WHERE tenant_id = #{tenantId} AND model_id = #{modelId} "
            + "ORDER BY version_no DESC")
    List<DefinitionPo> selectVersions(@Param("tenantId") long tenantId, @Param("modelId") long modelId);

    /** 随模型启停同步已发布定义状态（仅切换 ACTIVE ↔ DISABLED，不影响管理端挂起的 SUSPENDED）。 */
    @Update("UPDATE erp_approval_definition SET status = #{status} "
            + "WHERE tenant_id = #{tenantId} AND model_id = #{modelId} AND status = #{fromStatus}")
    int updateStatusByModel(@Param("tenantId") long tenantId, @Param("modelId") long modelId,
                            @Param("fromStatus") String fromStatus, @Param("status") String status);
}
