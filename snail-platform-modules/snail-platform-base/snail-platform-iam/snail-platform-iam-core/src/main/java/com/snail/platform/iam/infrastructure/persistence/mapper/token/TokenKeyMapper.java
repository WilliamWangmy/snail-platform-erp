package com.snail.platform.iam.infrastructure.persistence.mapper.token;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.iam.infrastructure.persistence.po.token.TokenKeyPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 平台令牌签发密钥数据访问；轮换与查询均经 BaseMapper 条件构造完成，无自定义 XML。
 */
@Mapper
public interface TokenKeyMapper extends BaseMapper<TokenKeyPo> {
}
