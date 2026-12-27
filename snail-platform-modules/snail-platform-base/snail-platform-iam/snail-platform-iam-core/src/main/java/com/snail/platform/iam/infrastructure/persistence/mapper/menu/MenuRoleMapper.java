package com.snail.platform.iam.infrastructure.persistence.mapper.menu;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.iam.infrastructure.persistence.po.menu.MenuRolePo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 角色-菜单授权数据访问；全量覆盖式维护，删除走通用 Wrapper。
 */
@Mapper
public interface MenuRoleMapper extends BaseMapper<MenuRolePo> {
}
