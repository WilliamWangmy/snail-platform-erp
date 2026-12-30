package com.snail.erp.common.infrastructure.persistence.mapper.id;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.common.infrastructure.persistence.po.id.IdRulePo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 编号规则 Mapper；自定义查询显式带 tenant_id 防止跨租户访问。
 */
@Mapper
public interface IdRuleMapper extends BaseMapper<IdRulePo> {

    /**
     * 按租户与规则编码查询。
     *
     * @param tenantId 租户 ID
     * @param ruleCode 规则编码
     * @return 规则或 null
     */
    @Select("SELECT * FROM common_id_rule WHERE tenant_id = #{tenantId} AND rule_code = #{ruleCode}")
    IdRulePo selectByCode(@Param("tenantId") long tenantId, @Param("ruleCode") String ruleCode);

    /**
     * 按租户与规则编码加行锁查询，用于串行化同一规则的号段分配。
     *
     * @param tenantId 租户 ID
     * @param ruleCode 规则编码
     * @return 加锁后的规则或 null
     */
    @Select("SELECT * FROM common_id_rule WHERE tenant_id = #{tenantId} AND rule_code = #{ruleCode} FOR UPDATE")
    IdRulePo selectByCodeForUpdate(@Param("tenantId") long tenantId, @Param("ruleCode") String ruleCode);

    /**
     * 按主键与租户查询，跨租户不可见。
     *
     * @param tenantId 租户 ID
     * @param id 规则主键
     * @return 规则或 null
     */
    @Select("SELECT * FROM common_id_rule WHERE tenant_id = #{tenantId} AND id = #{id}")
    IdRulePo selectByIdAndTenant(@Param("tenantId") long tenantId, @Param("id") long id);

    /**
     * 按主键与租户加行锁查询，用于规则更新与启停的乐观锁校验。
     *
     * @param tenantId 租户 ID
     * @param id 规则主键
     * @return 加锁后的规则或 null
     */
    @Select("SELECT * FROM common_id_rule WHERE tenant_id = #{tenantId} AND id = #{id} FOR UPDATE")
    IdRulePo selectByIdAndTenantForUpdate(@Param("tenantId") long tenantId, @Param("id") long id);
}
