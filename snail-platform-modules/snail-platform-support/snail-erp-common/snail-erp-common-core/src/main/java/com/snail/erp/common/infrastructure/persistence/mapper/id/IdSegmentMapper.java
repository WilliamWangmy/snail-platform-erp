package com.snail.erp.common.infrastructure.persistence.mapper.id;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.common.infrastructure.persistence.po.id.IdSegmentPo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 编号号段水位 Mapper。
 */
@Mapper
public interface IdSegmentMapper extends BaseMapper<IdSegmentPo> {

    /**
     * 按租户、规则与周期键查询水位。
     *
     * @param tenantId 租户 ID
     * @param ruleId 规则 ID
     * @param cycleKey 周期键
     * @return 号段水位或 null
     */
    @Select("SELECT * FROM common_id_segment WHERE tenant_id = #{tenantId} AND rule_id = #{ruleId} "
            + "AND cycle_key = #{cycleKey}")
    IdSegmentPo selectByCycle(@Param("tenantId") long tenantId, @Param("ruleId") long ruleId,
                              @Param("cycleKey") String cycleKey);
}
