package com.snail.platform.iam.infrastructure.persistence.repository;

import com.snail.platform.iam.domain.repository.SsoProviderRepository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.iam.api.dto.sso.SsoProviderView;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.sso.SsoProviderMapper;
import com.snail.platform.iam.infrastructure.persistence.po.sso.SsoProviderPo;
import java.util.List;
import org.springframework.stereotype.Repository;

/**
 * SSO 身份提供方持久化仓库：封装提供方列表与按编码查询并映射为只读视图。
 */
@Repository
public class SsoProviderRepositoryImpl implements SsoProviderRepository {

    /** IAM 模块持久化入口。 */
    private final IamPersistence persistence;

    /**
     * 创建 SSO 提供方仓库。
     *
     * @param persistence IAM 模块持久化入口
     */
    public SsoProviderRepositoryImpl(IamPersistence persistence) {
        this.persistence = persistence;
    }

    /**
     * 查询全部提供方，按编码升序。
     *
     * @return 提供方视图列表
     */
    public List<SsoProviderView> listAll() {
        return persistence.mapper(SsoProviderMapper.class).selectList(new LambdaQueryWrapper<SsoProviderPo>()
                        .orderByAsc(SsoProviderPo::getCode)).stream()
                .map(SsoProviderRepositoryImpl::toView).toList();
    }

    /**
     * 按编码查询提供方。
     *
     * @param code 提供方编码
     * @return 提供方视图；不存在返回 null
     */
    public SsoProviderView findByCode(String code) {
        return toView(persistence.mapper(SsoProviderMapper.class).selectOne(
                new LambdaQueryWrapper<SsoProviderPo>().eq(SsoProviderPo::getCode, code)));
    }

    private static SsoProviderView toView(SsoProviderPo po) {
        if (po == null) {
            return null;
        }
        return new SsoProviderView(po.getCode(), po.getProviderType(), po.getDisplayName(),
                po.getAuthorizationUrl(), po.getScopes(), po.getStatus());
    }
}
