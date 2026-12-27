package com.snail.platform.iam.infrastructure.convert;

import com.snail.platform.iam.api.dto.datarule.DataRuleView;
import com.snail.platform.iam.infrastructure.persistence.po.datarule.DataPermissionRulePo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;

/**
 * 数据规则 PO → 视图映射器；范围类型列经 valueOf 转 {@code DataScopeType}。
 */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface DataRuleConverter {

    /**
     * 规则转视图；PO 的 {@code scopeIdsAsList} 适配视图的 {@code scopeIds} 组件。
     *
     * @param po 规则 PO
     * @return 规则视图
     */
    @Mapping(source = "scopeIdsAsList", target = "scopeIds")
    DataRuleView toView(DataPermissionRulePo po);
}
