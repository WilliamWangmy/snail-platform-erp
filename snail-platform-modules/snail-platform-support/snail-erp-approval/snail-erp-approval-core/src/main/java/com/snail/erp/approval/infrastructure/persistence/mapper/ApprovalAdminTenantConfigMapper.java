package com.snail.erp.approval.infrastructure.persistence.mapper;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.approval.infrastructure.persistence.po.TenantConfigPo;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

/**
 * 审批租户配置 Mapper；按租户主键读写并显式绑定可信租户。
 */
@Mapper
public interface ApprovalAdminTenantConfigMapper extends BaseMapper<TenantConfigPo> {

    /**
     * 按租户查询审批配置。
     *
     * @param tenantId 可信租户 ID
     * @return 租户配置或 null
     */
    @Select("SELECT tenant_id, timezone, notification_channels_json, reject_default, retention_days, schema_mode, "
            + "updated_at FROM erp_approval_tenant_config WHERE tenant_id = #{tenantId}")
    @InterceptorIgnore(tenantLine = "true")
    TenantConfigPo selectByTenant(@Param("tenantId") long tenantId);

    /**
     * 新增租户审批配置。
     *
     * @param config 配置持久化对象（含可信租户主键）
     * @return 插入行数
     */
    @Insert("INSERT INTO erp_approval_tenant_config (tenant_id, timezone, notification_channels_json, "
            + "reject_default, retention_days, schema_mode, updated_at) VALUES (#{tenantId}, #{timezone}, "
            + "#{notificationChannelsJson}, #{rejectDefault}, #{retentionDays}, #{schemaMode}, #{updatedAt})")
    @InterceptorIgnore(tenantLine = "true")
    int insertConfig(TenantConfigPo config);

    /**
     * 按租户更新审批配置全量字段。
     *
     * @param config 配置持久化对象（含可信租户主键）
     * @return 更新行数
     */
    @Update("UPDATE erp_approval_tenant_config SET timezone = #{timezone}, "
            + "notification_channels_json = #{notificationChannelsJson}, reject_default = #{rejectDefault}, "
            + "retention_days = #{retentionDays}, schema_mode = #{schemaMode}, updated_at = #{updatedAt} "
            + "WHERE tenant_id = #{tenantId}")
    @InterceptorIgnore(tenantLine = "true")
    int updateConfig(TenantConfigPo config);
}
