package com.snail.platform.iam.infrastructure.persistence.mapper.sso;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.iam.infrastructure.persistence.po.sso.ClientPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 客户端注册数据访问；平台表，redirect_uris 为精确白名单。
 */
@Mapper
public interface ClientMapper extends BaseMapper<ClientPo> {
}
