package com.snail.platform.iam.infrastructure.convert;

import com.snail.platform.iam.api.dto.role.RoleView;
import com.snail.platform.iam.infrastructure.persistence.po.role.RolePo;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;

/**
 * 角色 PO → 视图映射器；默认数据范围列经 valueOf 转 {@code DataScopeType}。
 */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface RoleConverter {

    /**
     * 角色转视图。
     *
     * @param po 角色 PO
     * @return 角色视图
     */
    RoleView toView(RolePo po);
}
