package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.approval.infrastructure.persistence.po.RemoteServicePo;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 审批远程服务注册 Mapper；所有读写语句显式绑定可信租户。
 */
@Mapper
public interface ApprovalAdminRemoteServiceMapper extends BaseMapper<RemoteServicePo> {

    /**
     * 查询租户已注册的远程服务列表。
     *
     * @param tenantId 可信租户 ID
     * @return 按主键升序的远程服务
     */
    @Select("SELECT id, service_key, name, base_url, auth_type, secret_ref, timeout_ms, enabled, created_at, updated_at "
            + "FROM erp_approval_remote_service WHERE tenant_id = #{tenantId} ORDER BY id")
    @InterceptorIgnore(tenantLine = "true")
    List<RemoteServicePo> selectByTenant(@Param("tenantId") long tenantId);

    /**
     * 按主键与租户更新远程服务注册信息。
     *
     * @param service 含主键与可信租户的远程服务
     * @return 更新行数
     */
    @Update("UPDATE erp_approval_remote_service SET service_key = #{serviceKey}, name = #{name}, "
            + "base_url = #{baseUrl}, auth_type = #{authType,jdbcType=VARCHAR}, "
            + "secret_ref = #{secretRef,jdbcType=VARCHAR}, timeout_ms = #{timeoutMs}, enabled = #{enabled}, "
            + "updated_by = #{updatedBy}, updated_at = #{updatedAt} WHERE id = #{id} AND tenant_id = #{tenantId}")
    @InterceptorIgnore(tenantLine = "true")
    int updateByTenant(RemoteServicePo service);

    /**
     * 新增远程服务注册信息。
     *
     * @param service 含可信租户与审计字段的远程服务
     * @return 插入行数
     */
    @Insert("INSERT INTO erp_approval_remote_service (id, tenant_id, service_key, name, base_url, auth_type, "
            + "secret_ref, timeout_ms, enabled, created_by, created_at, updated_by, updated_at) "
            + "VALUES (#{id}, #{tenantId}, #{serviceKey}, #{name}, #{baseUrl}, #{authType,jdbcType=VARCHAR}, "
            + "#{secretRef,jdbcType=VARCHAR}, #{timeoutMs}, #{enabled}, #{createdBy}, #{createdAt}, "
            + "#{updatedBy}, #{updatedAt})")
    @InterceptorIgnore(tenantLine = "true")
    int insertService(RemoteServicePo service);

    /**
     * 按主键与租户删除远程服务注册信息。
     *
     * @param tenantId 可信租户 ID
     * @param id 远程服务主键
     * @return 删除行数
     */
    @Delete("DELETE FROM erp_approval_remote_service WHERE id = #{id} AND tenant_id = #{tenantId}")
    @InterceptorIgnore(tenantLine = "true")
    int deleteByTenant(@Param("tenantId") long tenantId, @Param("id") long id);
}
