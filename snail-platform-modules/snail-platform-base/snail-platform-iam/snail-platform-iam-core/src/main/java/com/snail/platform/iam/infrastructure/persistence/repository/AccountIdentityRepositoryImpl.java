package com.snail.platform.iam.infrastructure.persistence.repository;

import com.snail.platform.iam.domain.repository.AccountIdentityRepository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.iam.api.dto.sso.AccountIdentityView;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.sso.AccountIdentityMapper;
import com.snail.platform.iam.infrastructure.persistence.po.sso.AccountIdentityPo;
import java.util.List;
import org.springframework.stereotype.Repository;

/**
 * 账号外部身份绑定持久化仓库：按租户与账号查询绑定列表并映射为只读视图。
 */
@Repository
public class AccountIdentityRepositoryImpl implements AccountIdentityRepository {

    /** IAM 模块持久化入口。 */
    private final IamPersistence persistence;

    /**
     * 创建账号身份绑定仓库。
     *
     * @param persistence IAM 模块持久化入口
     */
    public AccountIdentityRepositoryImpl(IamPersistence persistence) {
        this.persistence = persistence;
    }

    /**
     * 查询当前租户指定账号的外部身份绑定，按提供方编码升序。
     *
     * @param tenantId 租户 ID
     * @param accountId 账号 ID
     * @return 身份绑定视图列表
     */
    public List<AccountIdentityView> listByAccount(long tenantId, long accountId) {
        return persistence.mapper(AccountIdentityMapper.class).selectList(
                        new LambdaQueryWrapper<AccountIdentityPo>()
                                .eq(AccountIdentityPo::getTenantId, tenantId)
                                .eq(AccountIdentityPo::getAccountId, accountId)
                                .orderByAsc(AccountIdentityPo::getProviderCode)).stream()
                .map(AccountIdentityRepositoryImpl::toView).toList();
    }

    private static AccountIdentityView toView(AccountIdentityPo po) {
        return new AccountIdentityView(po.getProviderCode(), po.getExternalSub(), po.getExternalUsername(),
                po.getExternalEmail(), po.getExternalDisplayName(), po.getLinkSource(), po.getStatus(),
                po.getLinkedAt(), po.getLastLoginAt());
    }
}
