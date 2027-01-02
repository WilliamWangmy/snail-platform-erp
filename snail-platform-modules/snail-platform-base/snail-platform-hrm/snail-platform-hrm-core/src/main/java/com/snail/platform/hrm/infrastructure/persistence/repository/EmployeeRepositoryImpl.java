package com.snail.platform.hrm.infrastructure.persistence.repository;

import com.snail.platform.framework.core.query.PageQuery;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.data.mybatis.PageAssembler;
import com.snail.platform.hrm.application.domain.EmployeeData;
import com.snail.platform.hrm.application.domain.EmployeeSummaryData;
import com.snail.platform.hrm.application.repository.EmployeeRepository;
import com.snail.platform.hrm.infrastructure.persistence.HrmPersistence;
import com.snail.platform.hrm.infrastructure.persistence.mapper.employee.EmployeeMapper;
import com.snail.platform.hrm.infrastructure.persistence.po.employee.EmployeePo;
import com.snail.platform.hrm.infrastructure.persistence.row.employee.EmployeeSummaryRow;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.stereotype.Component;

/**
 * 员工主档仓库实现。
 */
@Component
public class EmployeeRepositoryImpl implements EmployeeRepository {

    /** HRM 持久化入口。 */
    private final HrmPersistence persistence;

    /** 创建员工仓库实现。 */
    public EmployeeRepositoryImpl(HrmPersistence persistence) {
        this.persistence = persistence;
    }

    /** 获取员工 Mapper。 */
    private EmployeeMapper mapper() {
        return persistence.mapper(EmployeeMapper.class);
    }

    @Override
    public EmployeeData findById(long tenantId, long id) {
        return HrmRepositoryConverter.toData(mapper().selectCurrentById(tenantId, id));
    }

    @Override
    public EmployeeData lockById(long tenantId, long id) {
        return HrmRepositoryConverter.toData(mapper().selectCurrentByIdForUpdate(tenantId, id));
    }

    @Override
    public EmployeeData findByEmployeeNo(long tenantId, String employeeNo) {
        return HrmRepositoryConverter.toData(mapper().selectByEmployeeNo(tenantId, employeeNo));
    }

    @Override
    public PageResult<EmployeeSummaryData> page(long tenantId, String keyword, Long orgId, java.util.Set<Long> scopedOrgIds,
                                                LocalDate asOf, PageQuery query) {
        var page = PageAssembler.<EmployeeSummaryRow>toPage(query);
        var result = mapper().selectEmployeePage(page, tenantId, keyword, orgId, scopedOrgIds, asOf);
        return PageAssembler.toResult(result, query, row -> new EmployeeSummaryData(row.getId(),
                row.getEmployeeNo(), row.getName(), row.getOrgId(), row.getPositionId(),
                row.getEmploymentId(), row.getEmploymentStatus(), row.getValidFrom()));
    }

    @Override
    public Long currentPrimaryOrgId(long tenantId, long employeeId, LocalDate asOf) {
        return mapper().selectCurrentPrimaryOrgId(tenantId, employeeId, asOf);
    }

    @Override
    public EmployeeData insert(EmployeeData employee) {
        EmployeePo po = HrmRepositoryConverter.toPo(employee);
        mapper().insert(po);
        return HrmRepositoryConverter.toData(po);
    }

    @Override
    public int updateName(long tenantId, long id, int version, String name, long updaterId, Instant updateTime) {
        return mapper().updateName(tenantId, id, version, name, updaterId, updateTime, null);
    }
}
