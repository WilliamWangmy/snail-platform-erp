package com.snail.platform.iam.infrastructure.persistence.mapper.datarule;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.iam.infrastructure.persistence.po.datarule.DataPermissionRulePo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 数据权限规则数据访问；优先级读取在服务层以 orderBy 包装器完成。
 */
@Mapper
public interface DataPermissionRuleMapper extends BaseMapper<DataPermissionRulePo> {
}
