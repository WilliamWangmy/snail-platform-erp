package com.snail.erp.common.infrastructure.persistence.mapper.notify;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.common.infrastructure.persistence.po.notify.NotifyTemplatePo;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 通知模板头 Mapper；自定义查询显式带 tenant_id 防止跨租户访问。
 */
@Mapper
public interface NotifyTemplateMapper extends BaseMapper<NotifyTemplatePo> {

    /**
     * 按主键与租户查询模板头。
     *
     * @param tenantId 租户 ID
     * @param id 模板主键
     * @return 模板或 null
     */
    @Select("SELECT * FROM common_notify_template WHERE tenant_id = #{tenantId} AND id = #{id}")
    NotifyTemplatePo selectByIdAndTenant(@Param("tenantId") long tenantId, @Param("id") long id);

    /**
     * 按主键与租户加行锁查询，用于模板修改、版本生成与发布串行化。
     *
     * @param tenantId 租户 ID
     * @param id 模板主键
     * @return 加锁后的模板或 null
     */
    @Select("SELECT * FROM common_notify_template WHERE tenant_id = #{tenantId} AND id = #{id} FOR UPDATE")
    NotifyTemplatePo selectByIdAndTenantForUpdate(@Param("tenantId") long tenantId, @Param("id") long id);

    /**
     * 按租户、编码与通道查询模板头。
     *
     * @param tenantId 租户 ID
     * @param templateCode 模板编码
     * @param channel 通道
     * @return 模板或 null
     */
    @Select("SELECT * FROM common_notify_template WHERE tenant_id = #{tenantId} "
            + "AND template_code = #{templateCode} AND channel = #{channel}")
    NotifyTemplatePo selectByCodeAndChannel(@Param("tenantId") long tenantId,
                                            @Param("templateCode") String templateCode,
                                            @Param("channel") String channel);

    /**
     * 查询当前租户模板使用过的通知分类（用于偏好分类汇总）。
     *
     * @param tenantId 租户 ID
     * @return 去重后的分类列表
     */
    @Select("SELECT DISTINCT category FROM common_notify_template WHERE tenant_id = #{tenantId} ORDER BY category ASC")
    List<String> selectDistinctCategories(@Param("tenantId") long tenantId);
}
