package com.snail.platform.iam.infrastructure.persistence.mapper.account;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.iam.infrastructure.persistence.po.account.AccountTenantPo;
import org.apache.ibatis.annotations.Mapper;

/**
 * 账号租户归属数据访问；主法人唯一性由服务层事务内加锁校验。
 */
@Mapper
public interface AccountTenantMapper extends BaseMapper<AccountTenantPo> {
}
