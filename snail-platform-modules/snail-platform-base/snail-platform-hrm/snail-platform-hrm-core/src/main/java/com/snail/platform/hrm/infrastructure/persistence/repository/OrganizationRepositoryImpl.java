package com.snail.platform.hrm.infrastructure.persistence.repository;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.snail.platform.hrm.application.domain.OrganizationData;
import com.snail.platform.hrm.application.repository.OrganizationRepository;
import com.snail.platform.hrm.infrastructure.persistence.HrmPersistence;
import com.snail.platform.hrm.infrastructure.persistence.mapper.organization.OrganizationMapper;
import com.snail.platform.hrm.infrastructure.persistence.po.organization.OrganizationPo;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 组织主数据仓库实现：使用 Mapper 与 LambdaQueryWrapper 完成读写并转换为应用层数据。
 */
@Component
public class OrganizationRepositoryImpl implements OrganizationRepository {

    /** HRM 持久化入口。 */
    private final HrmPersistence persistence;

    /** 创建组织仓库实现。 */
    public OrganizationRepositoryImpl(HrmPersistence persistence) {
        this.persistence = persistence;
    }

    /** 获取组织 Mapper。 */
    private OrganizationMapper mapper() {
        return persistence.mapper(OrganizationMapper.class);
    }

    @Override
    public List<OrganizationData> findAll(long tenantId) {
        return mapper().selectAllByTenant(tenantId).stream().map(HrmRepositoryConverter::toData).toList();
    }

    @Override
    public List<OrganizationData> lockAll(long tenantId) {
        return mapper().selectAllForUpdate(tenantId).stream().map(HrmRepositoryConverter::toData).toList();
    }

    @Override
    public OrganizationData findById(long tenantId, long id) {
        return HrmRepositoryConverter.toData(mapper().selectCurrentById(tenantId, id));
    }

    @Override
    public OrganizationData lockById(long tenantId, long id) {
        return HrmRepositoryConverter.toData(mapper().selectCurrentByIdForUpdate(tenantId, id));
    }

    @Override
    public List<OrganizationData> findByIds(long tenantId, List<Long> ids) {
        return mapper().selectCurrentByIds(tenantId, ids).stream().map(HrmRepositoryConverter::toData).toList();
    }

    @Override
    public List<OrganizationData> lockByIds(long tenantId, List<Long> ids) {
        return mapper().selectCurrentByIdsForUpdate(tenantId, ids).stream()
                .map(HrmRepositoryConverter::toData).toList();
    }

    @Override
    public List<Long> findIdsByOrgType(long tenantId, String orgType) {
        return mapper().selectList(new LambdaQueryWrapper<OrganizationPo>()
                        .eq(OrganizationPo::getTenantId, tenantId)
                        .eq(OrganizationPo::getOrgType, orgType)
                        .eq(OrganizationPo::getDeleted, 0)
                        .orderByAsc(OrganizationPo::getId))
                .stream().map(OrganizationPo::getId).toList();
    }

    @Override
    public OrganizationData insert(OrganizationData organization) {
        OrganizationPo po = HrmRepositoryConverter.toPo(organization);
        mapper().insert(po);
        return HrmRepositoryConverter.toData(po);
    }

    @Override
    public int updateBasic(long tenantId, long id, int version, int sortOrder, long updaterId, Instant updateTime) {
        return mapper().updateBasic(tenantId, id, version, sortOrder, updaterId, updateTime, null);
    }

    @Override
    public int updateMove(long tenantId, long id, int version, Long parentId, int sortOrder, long updaterId,
                          Instant updateTime) {
        return mapper().updateMove(tenantId, id, version, parentId, sortOrder, updaterId, updateTime, null);
    }

    @Override
    public int updateStatus(long tenantId, long id, int version, String status, long updaterId, Instant updateTime) {
        return mapper().updateStatus(tenantId, id, version, status, updaterId, updateTime, null);
    }

    @Override
    public int countEnabledPositions(long tenantId, long orgId) {
        return mapper().countEnabledPositions(tenantId, orgId);
    }

    @Override
    public int countEffectiveAssignments(long tenantId, long orgId, LocalDate asOf) {
        return mapper().countEffectiveAssignments(tenantId, orgId, asOf);
    }

    @Override
    public int countActiveLegalEntityEmployments(long tenantId, long orgId) {
        return mapper().countActiveLegalEntityEmployments(tenantId, orgId);
    }
}
