package com.snail.platform.iam.infrastructure.persistence.mapper.sso;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.iam.infrastructure.persistence.po.sso.AccountIdentityPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 账号外部身份绑定数据访问；本人绑定查询按租户与账号谓词完成。
 */
@Mapper
public interface AccountIdentityMapper extends BaseMapper<AccountIdentityPo> {
}
