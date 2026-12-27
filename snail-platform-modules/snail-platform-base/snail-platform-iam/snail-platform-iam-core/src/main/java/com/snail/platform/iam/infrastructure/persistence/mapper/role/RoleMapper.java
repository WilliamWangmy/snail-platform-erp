package com.snail.platform.iam.infrastructure.persistence.mapper.role;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.iam.infrastructure.persistence.po.role.RolePo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 角色主档数据访问；通用 CRUD 走 BaseMapper。
 */
@Mapper
public interface RoleMapper extends BaseMapper<RolePo> {
}
