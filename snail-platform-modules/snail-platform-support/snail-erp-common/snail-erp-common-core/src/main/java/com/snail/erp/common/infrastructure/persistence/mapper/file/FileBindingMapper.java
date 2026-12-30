package com.snail.erp.common.infrastructure.persistence.mapper.file;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.erp.common.infrastructure.persistence.po.file.FileBindingPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 文件绑定关系 Mapper；查询与删除条件由服务层显式带 tenant_id 构造。
 */
@Mapper
public interface FileBindingMapper extends BaseMapper<FileBindingPo> {
}
