package com.snail.platform.iam.infrastructure.persistence.repository;

import com.snail.platform.iam.domain.repository.AccountRoleRepository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.iam.domain.model.AccountRoleData;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.role.AccountRoleMapper;
import com.snail.platform.iam.infrastructure.persistence.po.role.AccountRolePo;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Repository;

/**
 * 账号-角色授权持久化仓库：封装有效授权查询、受影响账号反查与全量覆盖。
 */
@Repository
public class AccountRoleRepositoryImpl implements AccountRoleRepository {

    /** IAM 模块持久化入口。 */
    private final IamPersistence persistence;

    /**
     * 创建账号角色仓库。
     *
     * @param persistence IAM 模块持久化入口
     */
    public AccountRoleRepositoryImpl(IamPersistence persistence) {
        this.persistence = persistence;
    }

    /**
     * 查询角色关联的全部账号 ID（去重升序，用于权限变更后吊销令牌与发布事件）。
     *
     * @param tenantId 租户 ID
     * @param roleId 角色 ID
     * @return 账号 ID 列表
     */
    public List<Long> accountIdsByRole(long tenantId, long roleId) {
        return persistence.mapper(AccountRoleMapper.class).selectList(new LambdaQueryWrapper<AccountRolePo>()
                        .eq(AccountRolePo::getTenantId, tenantId)
                        .eq(AccountRolePo::getRoleId, roleId))
                .stream().map(AccountRolePo::getAccountId).distinct().sorted().toList();
    }

    /**
     * 查询账号有效授权：状态 ACTIVE 且有效期覆盖当前时刻。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @param now 当前时刻
     * @return 授权列表
     */
    public List<AccountRoleData> listActiveGrants(long tenantId, long accountId, Instant now) {
        return persistence.mapper(AccountRoleMapper.class).selectList(new LambdaQueryWrapper<AccountRolePo>()
                        .eq(AccountRolePo::getTenantId, tenantId)
                        .eq(AccountRolePo::getAccountId, accountId)
                        .eq(AccountRolePo::getStatus, "ACTIVE")
                        .and(w -> w.isNull(AccountRolePo::getValidTo).or().gt(AccountRolePo::getValidTo, now))
                        .and(w -> w.isNull(AccountRolePo::getValidFrom).or().le(AccountRolePo::getValidFrom, now)))
                .stream().map(AccountRoleRepositoryImpl::toData).toList();
    }

    /**
     * 全量覆盖账号角色：物理删除旧授权后按去重排序结果重插 ACTIVE 授权。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @param roleIds 目标角色 ID 集合
     */
    public void replaceAccountRoles(long tenantId, long accountId, List<Long> roleIds) {
        AccountRoleMapper mapper = persistence.mapper(AccountRoleMapper.class);
        mapper.deleteByAccount(tenantId, accountId);
        for (Long roleId : roleIds.stream().distinct().sorted().toList()) {
            AccountRolePo grant = new AccountRolePo();
            grant.setTenantId(tenantId);
            grant.setAccountId(accountId);
            grant.setRoleId(roleId);
            grant.setStatus("ACTIVE");
            mapper.insert(grant);
        }
    }

    /**
     * 查询账号已绑定的角色 ID（去重，用于启动种子避免重复授权）。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @return 角色 ID 列表
     */
    public List<Long> roleIdsByAccount(long tenantId, long accountId) {
        return persistence.mapper(AccountRoleMapper.class).selectList(new LambdaQueryWrapper<AccountRolePo>()
                        .eq(AccountRolePo::getTenantId, tenantId)
                        .eq(AccountRolePo::getAccountId, accountId))
                .stream().map(AccountRolePo::getRoleId).distinct().toList();
    }

    private static AccountRoleData toData(AccountRolePo po) {
        AccountRoleData data = new AccountRoleData();
        data.setId(po.getId());
        data.setTenantId(po.getTenantId());
        data.setAccountId(po.getAccountId());
        data.setRoleId(po.getRoleId());
        data.setStatus(po.getStatus());
        data.setValidFrom(po.getValidFrom());
        data.setValidTo(po.getValidTo());
        data.setCreateTime(po.getCreateTime());
        data.setCreatorId(po.getCreatorId());
        data.setCreatorName(po.getCreatorName());
        data.setUpdaterId(po.getUpdaterId());
        data.setUpdateTime(po.getUpdateTime());
        data.setDeleted(po.getDeleted());
        data.setVersion(po.getVersion());
        return data;
    }
}
