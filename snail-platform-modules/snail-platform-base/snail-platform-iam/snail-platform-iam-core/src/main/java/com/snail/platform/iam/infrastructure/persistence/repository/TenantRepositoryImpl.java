package com.snail.platform.iam.infrastructure.persistence.repository;

import com.snail.platform.iam.domain.repository.TenantRepository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.iam.domain.model.TenantData;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.tenant.TenantMapper;
import com.snail.platform.iam.infrastructure.persistence.po.tenant.TenantPo;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Repository;

/**
 * 租户持久化仓库：封装租户表读写与 PO → 领域数据转换，向业务层屏蔽 Mapper 与 Wrapper。
 */
@Repository
public class TenantRepositoryImpl implements TenantRepository {

    /** IAM 模块持久化入口。 */
    private final IamPersistence persistence;

    /**
     * 创建租户仓库。
     *
     * @param persistence IAM 模块持久化入口
     */
    public TenantRepositoryImpl(IamPersistence persistence) {
        this.persistence = persistence;
    }

    /**
     * 按主键查询租户。
     *
     * @param id 租户 ID
     * @return 租户数据；不存在返回 null
     */
    public TenantData findById(long id) {
        return toData(persistence.mapper(TenantMapper.class).selectById(id));
    }

    /**
     * 按编码查询租户（不附加逻辑删除谓词，保持登录模式发现原语义）。
     *
     * @param code 租户编码
     * @return 租户数据；不存在返回 null
     */
    public TenantData findByCode(String code) {
        return toData(persistence.mapper(TenantMapper.class).selectOne(
                new LambdaQueryWrapper<TenantPo>().eq(TenantPo::getCode, code)));
    }

    /**
     * 按编码查询未删除租户（启动种子使用）。
     *
     * @param code 租户编码
     * @return 租户数据；不存在返回 null
     */
    public TenantData findUndeletedByCode(String code) {
        return toData(persistence.mapper(TenantMapper.class).selectOne(
                new LambdaQueryWrapper<TenantPo>().eq(TenantPo::getCode, code).eq(TenantPo::getDeleted, 0)));
    }

    /**
     * 列出全部租户（密码登录按用户名收集候选账号使用）。
     *
     * @return 租户数据列表
     */
    public List<TenantData> listAll() {
        return persistence.mapper(TenantMapper.class).selectList(null).stream()
                .map(TenantRepositoryImpl::toData).toList();
    }

    /**
     * 列出启用状态租户，按主键升序。
     *
     * @return 租户数据列表
     */
    public List<TenantData> listEnabled() {
        return persistence.mapper(TenantMapper.class).selectList(new LambdaQueryWrapper<TenantPo>()
                        .eq(TenantPo::getStatus, "ENABLED").orderByAsc(TenantPo::getId)).stream()
                .map(TenantRepositoryImpl::toData).toList();
    }

    /**
     * 创建 bootstrap 默认租户，写入固定审计字段。
     *
     * @param code 租户编码
     * @param name 租户名称
     * @param defaultLegalEntityId 默认法人 ID
     * @return 新建租户数据（含主键）
     */
    public TenantData createDefault(String code, String name, Long defaultLegalEntityId) {
        TenantMapper mapper = persistence.mapper(TenantMapper.class);
        TenantPo po = new TenantPo();
        po.setCode(code);
        po.setName(name);
        po.setStatus("ENABLED");
        po.setLocalLoginEnabled(1);
        po.setDefaultLegalEntityId(defaultLegalEntityId);
        Instant now = Instant.now();
        po.setCreatorId(0L);
        po.setCreatorName("bootstrap");
        po.setCreateTime(now);
        po.setUpdaterId(0L);
        po.setUpdateTime(now);
        mapper.insert(po);
        return toData(po);
    }

    /**
     * 租户未绑定默认法人且入参非空时绑定并更新，返回最新租户数据。
     *
     * @param tenantId 租户 ID
     * @param defaultLegalEntityId 默认法人 ID
     * @return 最新租户数据
     */
    public TenantData bindDefaultLegalEntityIfAbsent(long tenantId, Long defaultLegalEntityId) {
        TenantMapper mapper = persistence.mapper(TenantMapper.class);
        TenantPo po = mapper.selectById(tenantId);
        if (po != null && po.getDefaultLegalEntityId() == null && defaultLegalEntityId != null) {
            po.setDefaultLegalEntityId(defaultLegalEntityId);
            po.setUpdaterId(0L);
            po.setUpdateTime(Instant.now());
            mapper.updateById(po);
        }
        return toData(po);
    }

    /**
     * 按版本号更新本地登录开关，返回影响行数。
     *
     * @param id 租户 ID
     * @param version 期望版本
     * @param localLoginEnabled 本地登录开关（1 允许 / 0 禁止）
     * @param updaterId 更新人 ID
     * @param updateTime 更新时间
     * @return 影响行数
     */
    public int updateLoginPolicy(long id, int version, int localLoginEnabled, Long updaterId, Instant updateTime) {
        return persistence.mapper(TenantMapper.class).updateLoginPolicy(id, version, localLoginEnabled, updaterId, updateTime);
    }

    private static TenantData toData(TenantPo po) {
        if (po == null) {
            return null;
        }
        TenantData data = new TenantData();
        data.setId(po.getId());
        data.setCode(po.getCode());
        data.setName(po.getName());
        data.setDefaultLegalEntityId(po.getDefaultLegalEntityId());
        data.setDefaultIssuerCode(po.getDefaultIssuerCode());
        data.setStatus(po.getStatus());
        data.setLocalLoginEnabled(po.getLocalLoginEnabled());
        data.setCreatorId(po.getCreatorId());
        data.setCreatorName(po.getCreatorName());
        data.setCreateTime(po.getCreateTime());
        data.setUpdaterId(po.getUpdaterId());
        data.setUpdateTime(po.getUpdateTime());
        data.setDeleted(po.getDeleted());
        data.setVersion(po.getVersion());
        return data;
    }
}
