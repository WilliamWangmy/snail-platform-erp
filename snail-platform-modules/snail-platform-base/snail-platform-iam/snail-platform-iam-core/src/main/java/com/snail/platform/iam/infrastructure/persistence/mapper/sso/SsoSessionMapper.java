package com.snail.platform.iam.infrastructure.persistence.mapper.sso;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.iam.infrastructure.persistence.po.sso.SsoSessionPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * SSO 会话数据访问；只追加 + 终态标记，禁止物理删除。
 */
@Mapper
public interface SsoSessionMapper extends BaseMapper<SsoSessionPo> {
}
