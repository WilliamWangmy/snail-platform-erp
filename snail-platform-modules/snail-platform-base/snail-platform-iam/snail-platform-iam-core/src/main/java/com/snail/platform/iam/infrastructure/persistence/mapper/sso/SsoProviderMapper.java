package com.snail.platform.iam.infrastructure.persistence.mapper.sso;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.iam.infrastructure.persistence.po.sso.SsoProviderPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 第三方身份提供方目录数据访问；平台表，不参与租户行过滤。
 */
@Mapper
public interface SsoProviderMapper extends BaseMapper<SsoProviderPo> {
}
