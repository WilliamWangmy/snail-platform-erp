package com.snail.platform.iam.infrastructure.persistence.mapper.permission;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.iam.infrastructure.persistence.po.permission.PermissionPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 全域权限码注册数据访问；平台表，不参与租户行过滤。
 */
@Mapper
public interface PermissionMapper extends BaseMapper<PermissionPo> {
}
