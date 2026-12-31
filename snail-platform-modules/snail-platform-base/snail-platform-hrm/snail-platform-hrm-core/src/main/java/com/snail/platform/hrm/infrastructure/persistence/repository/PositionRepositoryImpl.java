package com.snail.platform.hrm.infrastructure.persistence.repository;

import com.snail.platform.framework.core.query.PageQuery;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.data.mybatis.PageAssembler;
import com.snail.platform.hrm.application.domain.PositionData;
import com.snail.platform.hrm.application.repository.PositionRepository;
import com.snail.platform.hrm.infrastructure.persistence.HrmPersistence;
import com.snail.platform.hrm.infrastructure.persistence.mapper.position.PositionMapper;
import com.snail.platform.hrm.infrastructure.persistence.po.position.PositionPo;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 岗位主数据仓库实现。
 */
@Component
public class PositionRepositoryImpl implements PositionRepository {

    /** HRM 持久化入口。 */
    private final HrmPersistence persistence;

    /** 创建岗位仓库实现。 */
    public PositionRepositoryImpl(HrmPersistence persistence) {
        this.persistence = persistence;
    }

    /** 获取岗位 Mapper。 */
    private PositionMapper mapper() {
        return persistence.mapper(PositionMapper.class);
    }

    @Override
    public PositionData findById(long tenantId, long id) {
        return HrmRepositoryConverter.toData(mapper().selectCurrentById(tenantId, id));
    }

    @Override
    public PositionData lockById(long tenantId, long id) {
        return HrmRepositoryConverter.toData(mapper().selectCurrentByIdForUpdate(tenantId, id));
    }

    @Override
    public List<PositionData> findByIds(long tenantId, List<Long> ids) {
        return mapper().selectCurrentByIds(tenantId, ids).stream().map(HrmRepositoryConverter::toData).toList();
    }

    @Override
    public int countByCode(long tenantId, String code) {
        return mapper().countByCode(tenantId, code);
    }

    @Override
    public PageResult<PositionData> page(long tenantId, Long orgId, String status, String keyword, PageQuery query) {
        var page = PageAssembler.<PositionPo>toPage(query);
        var result = mapper().selectPageByFilter(page, tenantId, orgId, status, keyword);
        return PageAssembler.toResult(result, query, HrmRepositoryConverter::toData);
    }

    @Override
    public int countEffectiveAssignments(long tenantId, long positionId, LocalDate asOf) {
        return mapper().countEffectiveAssignments(tenantId, positionId, asOf);
    }

    @Override
    public PositionData insert(PositionData position) {
        PositionPo po = HrmRepositoryConverter.toPo(position);
        mapper().insert(po);
        return HrmRepositoryConverter.toData(po);
    }

    @Override
    public int updateBasic(long tenantId, long id, int version, int sortOrder, long updaterId, Instant updateTime) {
        return mapper().updateBasic(tenantId, id, version, sortOrder, updaterId, updateTime, null);
    }

    @Override
    public int updateStatus(long tenantId, long id, int version, String status, long updaterId, Instant updateTime) {
        return mapper().updateStatus(tenantId, id, version, status, updaterId, updateTime, null);
    }
}
