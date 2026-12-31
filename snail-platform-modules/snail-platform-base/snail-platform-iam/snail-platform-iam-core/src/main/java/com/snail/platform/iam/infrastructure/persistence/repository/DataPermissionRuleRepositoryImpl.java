package com.snail.platform.iam.infrastructure.persistence.repository;

import com.snail.platform.iam.domain.repository.DataPermissionRuleRepository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.security.data.DataPermissionDecision;
import com.snail.platform.iam.api.dto.datarule.DataRuleView;
import com.snail.platform.iam.domain.DataScopeResolver;
import com.snail.platform.iam.domain.model.DataPermissionRuleData;
import com.snail.platform.iam.infrastructure.convert.DataRuleConverter;
import com.snail.platform.iam.infrastructure.persistence.IamPersistence;
import com.snail.platform.iam.infrastructure.persistence.mapper.datarule.DataPermissionRuleMapper;
import com.snail.platform.iam.infrastructure.persistence.po.datarule.DataPermissionRulePo;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

/**
 * 数据权限规则持久化仓库：封装规则读写、租户域存在性判断，并在仓库内完成规则 PO 向范围裁决器的桥接。
 */
@Repository
public class DataPermissionRuleRepositoryImpl implements DataPermissionRuleRepository {

    /** IAM 模块持久化入口。 */
    private final IamPersistence persistence;
    /** 数据规则 PO → 视图转换器。 */
    private final DataRuleConverter ruleConverter;

    /**
     * 创建数据权限规则仓库。
     *
     * @param persistence IAM 模块持久化入口
     * @param ruleConverter 数据规则视图转换器
     */
    public DataPermissionRuleRepositoryImpl(IamPersistence persistence, DataRuleConverter ruleConverter) {
        this.persistence = persistence;
        this.ruleConverter = ruleConverter;
    }

    /**
     * 按租户与主键查询未删除规则。
     *
     * @param tenantId 租户 ID
     * @param id 规则 ID
     * @return 规则数据；不存在返回 null
     */
    public DataPermissionRuleData findInTenant(long tenantId, long id) {
        return toData(persistence.mapper(DataPermissionRuleMapper.class).selectOne(
                new LambdaQueryWrapper<DataPermissionRulePo>()
                        .eq(DataPermissionRulePo::getTenantId, tenantId)
                        .eq(DataPermissionRulePo::getId, id)
                        .eq(DataPermissionRulePo::getDeleted, 0)));
    }

    /**
     * 判断租户下某资源域是否存在未删除规则。
     *
     * @param tenantId 租户 ID
     * @param domain 资源域
     * @return true 表示存在
     */
    public boolean existsDomain(long tenantId, String domain) {
        Long count = persistence.mapper(DataPermissionRuleMapper.class).selectCount(
                new LambdaQueryWrapper<DataPermissionRulePo>()
                        .eq(DataPermissionRulePo::getTenantId, tenantId)
                        .eq(DataPermissionRulePo::getDeleted, 0)
                        .eq(DataPermissionRulePo::getDomain, domain));
        return count != null && count > 0;
    }

    /**
     * 查询主体规则（启用、未删除），按优先级升序。
     *
     * @param tenantId 租户 ID
     * @param domain 资源域
     * @param principalType 主体类型
     * @param principalId 主体 ID
     * @return 规则数据列表
     */
    public List<DataPermissionRuleData> listEnabledByPrincipal(long tenantId, String domain,
                                                               String principalType, long principalId) {
        return persistence.mapper(DataPermissionRuleMapper.class).selectList(
                        new LambdaQueryWrapper<DataPermissionRulePo>()
                                .eq(DataPermissionRulePo::getTenantId, tenantId)
                                .eq(DataPermissionRulePo::getDeleted, 0)
                                .eq(DataPermissionRulePo::getStatus, "ENABLED")
                                .eq(DataPermissionRulePo::getDomain, domain)
                                .eq(DataPermissionRulePo::getPrincipalType, principalType)
                                .eq(DataPermissionRulePo::getPrincipalId, principalId)
                                .orderByAsc(DataPermissionRulePo::getPriority)).stream()
                .map(DataPermissionRuleRepositoryImpl::toData).toList();
    }

    /**
     * 查询多个角色在资源域下的启用规则，按优先级升序。
     *
     * @param tenantId 租户 ID
     * @param domain 资源域
     * @param roleIds 角色 ID 集合
     * @return 规则数据列表
     */
    public List<DataPermissionRuleData> listEnabledByRoles(long tenantId, String domain, Collection<Long> roleIds) {
        return persistence.mapper(DataPermissionRuleMapper.class).selectList(
                        new LambdaQueryWrapper<DataPermissionRulePo>()
                                .eq(DataPermissionRulePo::getTenantId, tenantId)
                                .eq(DataPermissionRulePo::getDeleted, 0)
                                .eq(DataPermissionRulePo::getStatus, "ENABLED")
                                .eq(DataPermissionRulePo::getDomain, domain)
                                .eq(DataPermissionRulePo::getPrincipalType, "ROLE")
                                .in(DataPermissionRulePo::getPrincipalId, roleIds)
                                .orderByAsc(DataPermissionRulePo::getPriority)).stream()
                .map(DataPermissionRuleRepositoryImpl::toData).toList();
    }

    /**
     * 插入规则并回填主键。
     *
     * @param data 规则数据
     * @return 带主键的规则数据
     */
    public DataPermissionRuleData insert(DataPermissionRuleData data) {
        DataPermissionRulePo po = toPo(data);
        persistence.mapper(DataPermissionRuleMapper.class).insert(po);
        return toData(po);
    }

    /**
     * 以期望版本整行更新规则（@Version 乐观锁），返回是否更新成功。
     *
     * @param data 规则数据
     * @param expectedVersion 期望版本
     * @return true 表示影响 1 行
     */
    public boolean updateOptimistic(DataPermissionRuleData data, int expectedVersion) {
        DataPermissionRulePo po = toPo(data);
        po.setVersion(expectedVersion);
        return persistence.mapper(DataPermissionRuleMapper.class).updateById(po) == 1;
    }

    /**
     * 分页查询规则视图。
     *
     * @param tenantId 租户 ID
     * @param page 页码
     * @param size 每页大小
     * @param domain 资源域过滤，可空
     * @return 规则视图分页结果
     */
    public PageResult<DataRuleView> page(long tenantId, int page, int size, String domain) {
        LambdaQueryWrapper<DataPermissionRulePo> wrapper = new LambdaQueryWrapper<DataPermissionRulePo>()
                .eq(DataPermissionRulePo::getTenantId, tenantId)
                .eq(DataPermissionRulePo::getDeleted, 0)
                .eq(StringUtils.hasText(domain), DataPermissionRulePo::getDomain, domain)
                .orderByAsc(DataPermissionRulePo::getPriority)
                .orderByAsc(DataPermissionRulePo::getId);
        IPage<DataPermissionRulePo> result = persistence.mapper(DataPermissionRuleMapper.class)
                .selectPage(Page.of(page, size), wrapper);
        List<DataRuleView> items = result.getRecords().stream().map(ruleConverter::toView).toList();
        return PageResult.of(items, result.getTotal(), page, size);
    }

    /**
     * 将规则数据转回持久化对象后交给领域范围裁决器计算最终决策；PO 不离开仓库层。
     *
     * @param resolver 范围裁决器
     * @param rules 规则数据
     * @param accountId 账号 ID
     * @return 数据权限决策
     */
    public DataPermissionDecision resolve(DataScopeResolver resolver, List<DataPermissionRuleData> rules,
                                          long accountId) {
        List<DataPermissionRulePo> pos = rules.stream().map(DataPermissionRuleRepositoryImpl::toPo).toList();
        return resolver.resolve(pos, accountId);
    }

    /**
     * 规则数据转视图。
     *
     * @param data 规则数据
     * @return 规则视图
     */
    public DataRuleView toView(DataPermissionRuleData data) {
        return ruleConverter.toView(toPo(data));
    }

    private static DataPermissionRuleData toData(DataPermissionRulePo po) {
        if (po == null) {
            return null;
        }
        DataPermissionRuleData data = new DataPermissionRuleData();
        data.setId(po.getId());
        data.setTenantId(po.getTenantId());
        data.setPrincipalType(po.getPrincipalType());
        data.setPrincipalId(po.getPrincipalId());
        data.setDomain(po.getDomain());
        data.setResourceType(po.getResourceType());
        data.setScopeType(po.getScopeType());
        data.setScopeIds(po.getScopeIds());
        data.setPriority(po.getPriority());
        data.setStatus(po.getStatus());
        data.setCreatorId(po.getCreatorId());
        data.setCreatorName(po.getCreatorName());
        data.setCreateTime(po.getCreateTime());
        data.setUpdaterId(po.getUpdaterId());
        data.setUpdateTime(po.getUpdateTime());
        data.setDeleted(po.getDeleted());
        data.setVersion(po.getVersion());
        return data;
    }

    private static DataPermissionRulePo toPo(DataPermissionRuleData data) {
        DataPermissionRulePo po = new DataPermissionRulePo();
        po.setId(data.getId());
        po.setTenantId(data.getTenantId());
        po.setPrincipalType(data.getPrincipalType());
        po.setPrincipalId(data.getPrincipalId());
        po.setDomain(data.getDomain());
        po.setResourceType(data.getResourceType());
        po.setScopeType(data.getScopeType());
        po.setScopeIds(data.getScopeIds());
        po.setPriority(data.getPriority());
        po.setStatus(data.getStatus());
        po.setCreatorId(data.getCreatorId());
        po.setCreatorName(data.getCreatorName());
        po.setCreateTime(data.getCreateTime());
        po.setUpdaterId(data.getUpdaterId());
        po.setUpdateTime(data.getUpdateTime());
        po.setDeleted(data.getDeleted());
        po.setVersion(data.getVersion());
        return po;
    }
}
