package com.snail.platform.iam.infrastructure.convert;

import com.snail.platform.iam.api.dto.permission.PermissionView;
import com.snail.platform.iam.infrastructure.persistence.po.permission.PermissionPo;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;

/**
 * 权限码 PO → 视图映射器（全字段同名直传）。
 */
@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface PermissionConverter {

    /**
     * 权限码转视图。
     *
     * @param po 权限码 PO
     * @return 权限码视图
     */
    PermissionView toView(PermissionPo po);
}
