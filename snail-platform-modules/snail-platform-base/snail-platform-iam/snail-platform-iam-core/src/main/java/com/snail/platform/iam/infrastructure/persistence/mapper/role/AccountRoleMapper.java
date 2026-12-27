package com.snail.platform.iam.infrastructure.persistence.mapper.role;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.snail.platform.iam.infrastructure.persistence.po.role.AccountRolePo;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 账号角色授权数据访问；全量覆盖式维护。
 */
@Mapper
public interface AccountRoleMapper extends BaseMapper<AccountRolePo> {

    /**
     * 删除账号当前全部授权，供全量覆盖前清空。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @return 删除行数
     */
    int deleteByAccount(@Param("tenantId") long tenantId, @Param("accountId") long accountId);
}
