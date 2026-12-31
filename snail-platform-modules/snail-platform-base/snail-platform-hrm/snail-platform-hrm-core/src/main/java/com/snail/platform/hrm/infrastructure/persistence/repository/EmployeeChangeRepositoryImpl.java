package com.snail.platform.hrm.infrastructure.persistence.repository;

import com.snail.platform.framework.core.query.PageQuery;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.data.mybatis.PageAssembler;
import com.snail.platform.hrm.application.domain.EmployeeChangeData;
import com.snail.platform.hrm.application.repository.EmployeeChangeRepository;
import com.snail.platform.hrm.infrastructure.persistence.HrmPersistence;
import com.snail.platform.hrm.infrastructure.persistence.mapper.change.EmployeeChangeMapper;
import com.snail.platform.hrm.infrastructure.persistence.po.change.EmployeeChangePo;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

/**
 * 只追加异动流水仓库实现。
 */
@Component
public class EmployeeChangeRepositoryImpl implements EmployeeChangeRepository {

    /** HRM 持久化入口。 */
    private final HrmPersistence persistence;

    /** 创建异动流水仓库实现。 */
    public EmployeeChangeRepositoryImpl(HrmPersistence persistence) {
        this.persistence = persistence;
    }

    /** 获取异动流水 Mapper。 */
    private EmployeeChangeMapper mapper() {
        return persistence.mapper(EmployeeChangeMapper.class);
    }

    @Override
    public EmployeeChangeData findByRequestId(long tenantId, String requestId) {
        return HrmRepositoryConverter.toData(mapper().selectByRequestId(tenantId, requestId));
    }

    @Override
    public int countByEmployeeAndEffectiveDate(long tenantId, long employeeId, LocalDate effectiveDate) {
        return mapper().countByEmployeeAndEffectiveDate(tenantId, employeeId, effectiveDate);
    }

    @Override
    public PageResult<EmployeeChangeData> page(long tenantId, long employeeId, String changeType,
                                               LocalDate fromDate, LocalDate toDate, PageQuery query) {
        var page = PageAssembler.<EmployeeChangePo>toPage(query);
        var result = mapper().selectChangePage(page, tenantId, employeeId, changeType, fromDate, toDate);
        return PageAssembler.toResult(result, query, HrmRepositoryConverter::toData);
    }

    @Override
    public EmployeeChangeData insert(EmployeeChangeData change) {
        EmployeeChangePo po = HrmRepositoryConverter.toPo(change);
        mapper().insert(po);
        return HrmRepositoryConverter.toData(po);
    }
}
