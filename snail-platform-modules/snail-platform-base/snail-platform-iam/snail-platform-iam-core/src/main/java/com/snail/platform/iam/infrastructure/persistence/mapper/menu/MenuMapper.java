package com.snail.platform.iam.infrastructure.persistence.mapper.menu;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.iam.infrastructure.persistence.po.menu.MenuPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 菜单主档数据访问；CRUD 由 MyBatis-Plus 通用方法覆盖，无自定义 SQL。
 */
@Mapper
public interface MenuMapper extends BaseMapper<MenuPo> {
}
