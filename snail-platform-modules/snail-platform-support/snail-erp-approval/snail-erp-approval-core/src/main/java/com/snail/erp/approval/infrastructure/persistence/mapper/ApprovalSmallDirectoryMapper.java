package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.snail.erp.approval.infrastructure.persistence.row.ApprovalDirectoryAccountNameRow;
import com.snail.erp.approval.infrastructure.persistence.row.ApprovalDirectoryOrgRow;
import com.snail.erp.approval.infrastructure.persistence.row.ApprovalDirectoryRoleRow;
import com.snail.erp.approval.infrastructure.persistence.row.ApprovalDirectoryUserRow;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 审批目录同库 IAM 快照查询持久层。
 *
 * <p>查询跨 schema 访问 IAM 表，必须绕过多租户拦截器并由 SQL 显式携带 tenant_id 条件。</p>
 */
@Mapper
public interface ApprovalSmallDirectoryMapper {

    /** 按登录名、姓名或工号模糊查询当前租户启用账号。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id, username, display_name, employee_no, email, mobile "
            + "FROM snail_platform_iam.iam_account "
            + "WHERE tenant_id = #{tenantId} AND deleted = 0 AND status = 'ACTIVE' "
            + "AND (username LIKE #{keywordPattern} OR display_name LIKE #{keywordPattern} OR employee_no LIKE #{keywordPattern}) "
            + "ORDER BY display_name LIMIT #{limit}")
    List<ApprovalDirectoryUserRow> searchUsers(@Param("tenantId") long tenantId,
                                               @Param("keywordPattern") String keywordPattern,
                                               @Param("limit") int limit);

    /** 查询当前租户启用角色。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT id, code, name, role_type, status FROM snail_platform_iam.iam_role "
            + "WHERE tenant_id = #{tenantId} AND status IN ('ACTIVE', 'ENABLED') AND deleted = 0 ORDER BY name")
    List<ApprovalDirectoryRoleRow> selectRoles(@Param("tenantId") long tenantId);

    /** 按组织名称或编码模糊查询当前租户组织快照。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT org_id, parent_org_id, org_type, code, org_name, materialized_path "
            + "FROM snail_platform_iam.iam_org_snapshot "
            + "WHERE tenant_id = #{tenantId} AND deleted = 0 AND status = 'ENABLED' "
            + "AND (org_name LIKE #{keywordPattern} OR code LIKE #{keywordPattern}) "
            + "ORDER BY materialized_path LIMIT 100")
    List<ApprovalDirectoryOrgRow> selectOrgLeaders(@Param("tenantId") long tenantId,
                                                   @Param("keywordPattern") String keywordPattern);

    /** 查询账号在有效期内且已启用的角色组 ID。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT DISTINCT g FROM ("
            + "SELECT CAST(ar.role_id AS CHAR) AS g FROM snail_platform_iam.iam_account_role ar "
            + "WHERE ar.tenant_id = #{tenantId} AND ar.account_id = #{userId} AND ar.status = 'ACTIVE' AND ar.deleted = 0 "
            + "AND (ar.valid_from IS NULL OR ar.valid_from <= CURRENT_TIMESTAMP) "
            + "AND (ar.valid_to IS NULL OR ar.valid_to >= CURRENT_TIMESTAMP) "
            + "UNION "
            + "SELECT r.code AS g FROM snail_platform_iam.iam_account_role ar "
            + "JOIN snail_platform_iam.iam_role r ON r.id = ar.role_id AND r.tenant_id = ar.tenant_id "
            + "WHERE ar.tenant_id = #{tenantId} AND ar.account_id = #{userId} AND ar.status = 'ACTIVE' AND ar.deleted = 0 "
            + "AND r.status IN ('ACTIVE', 'ENABLED') AND r.deleted = 0 "
            + "AND (ar.valid_from IS NULL OR ar.valid_from <= CURRENT_TIMESTAMP) "
            + "AND (ar.valid_to IS NULL OR ar.valid_to >= CURRENT_TIMESTAMP)) t WHERE g IS NOT NULL AND g <> ''")
    List<String> selectUserGroupIds(@Param("tenantId") long tenantId, @Param("userId") String userId);

    /** 展开角色组下的启用账号 ID。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("<script>"
            + "SELECT DISTINCT CAST(ar.account_id AS CHAR) FROM snail_platform_iam.iam_account_role ar "
            + "JOIN snail_platform_iam.iam_account a ON a.id = ar.account_id AND a.tenant_id = ar.tenant_id "
            + "JOIN snail_platform_iam.iam_role r ON r.id = ar.role_id AND r.tenant_id = ar.tenant_id "
            + "WHERE ar.tenant_id = #{tenantId} AND (ar.role_id IN "
            + "<foreach collection='groupIds' item='gid' open='(' separator=',' close=')'>#{gid}</foreach> "
            + "OR r.code IN "
            + "<foreach collection='groupIds' item='gid' open='(' separator=',' close=')'>#{gid}</foreach>) "
            + "AND ar.status = 'ACTIVE' AND ar.deleted = 0 AND a.deleted = 0 AND a.status = 'ACTIVE'"
            + "</script>")
    List<String> selectGroupMemberIds(@Param("tenantId") long tenantId, @Param("groupIds") List<String> groupIds);

    /** 批量查询账号 ID 与展示名。 */
    @InterceptorIgnore(tenantLine = "true")
    @Select("<script>"
            + "SELECT CAST(id AS CHAR) AS id, display_name AS name FROM snail_platform_iam.iam_account "
            + "WHERE tenant_id = #{tenantId} AND id IN "
            + "<foreach collection='userIds' item='uid' open='(' separator=',' close=')'>#{uid}</foreach>"
            + "</script>")
    List<ApprovalDirectoryAccountNameRow> selectAccountNames(@Param("tenantId") long tenantId,
                                                             @Param("userIds") List<String> userIds);
}
