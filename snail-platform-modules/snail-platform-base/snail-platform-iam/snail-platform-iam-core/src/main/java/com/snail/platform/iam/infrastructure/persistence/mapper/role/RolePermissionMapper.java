package com.snail.platform.iam.infrastructure.persistence.mapper.role;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.iam.infrastructure.persistence.po.role.RolePermissionPo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 角色权限授权数据访问；全量覆盖式维护。
 */
@Mapper
public interface RolePermissionMapper extends BaseMapper<RolePermissionPo> {

    /**
     * 删除角色当前全部授权，供全量覆盖前清空。
     *
     * @param tenantId 租户 ID
     * @param roleId 角色 ID
     * @return 删除行数
     */
    int deleteByRole(@Param("tenantId") long tenantId, @Param("roleId") long roleId);
}
