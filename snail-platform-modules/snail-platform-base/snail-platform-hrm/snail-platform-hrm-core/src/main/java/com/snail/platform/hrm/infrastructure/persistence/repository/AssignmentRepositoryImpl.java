package com.snail.platform.hrm.infrastructure.persistence.repository;

import com.snail.platform.framework.core.query.PageQuery;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.data.mybatis.PageAssembler;
import com.snail.platform.hrm.application.domain.AssignmentData;
import com.snail.platform.hrm.application.domain.OrgHeadcountResult;
import com.snail.platform.hrm.application.domain.ProbationDueData;
import com.snail.platform.hrm.application.domain.RosterData;
import com.snail.platform.hrm.application.domain.SubordinateData;
import com.snail.platform.hrm.application.repository.AssignmentRepository;
import com.snail.platform.hrm.infrastructure.persistence.HrmPersistence;
import com.snail.platform.hrm.infrastructure.persistence.mapper.employee.AssignmentMapper;
import com.snail.platform.hrm.infrastructure.persistence.po.employee.AssignmentPo;
import com.snail.platform.hrm.infrastructure.persistence.row.report.OrgHeadcountData;
import com.snail.platform.hrm.infrastructure.persistence.row.report.ProbationDueRowData;
import com.snail.platform.hrm.infrastructure.persistence.row.report.RosterRowData;
import com.snail.platform.hrm.infrastructure.persistence.row.report.SubordinateRowData;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * 有效期任职与人事报表仓库实现。
 */
@Component
public class AssignmentRepositoryImpl implements AssignmentRepository {

    /** HRM 持久化入口。 */
    private final HrmPersistence persistence;

    /** 创建任职仓库实现。 */
    public AssignmentRepositoryImpl(HrmPersistence persistence) {
        this.persistence = persistence;
    }

    /** 获取任职 Mapper。 */
    private AssignmentMapper mapper() {
        return persistence.mapper(AssignmentMapper.class);
    }

    @Override
    public AssignmentData findById(long tenantId, long id) {
        return HrmRepositoryConverter.toData(mapper().selectCurrentById(tenantId, id));
    }

    @Override
    public List<AssignmentData> findByEmployeeId(long tenantId, long employeeId) {
        return mapper().selectByEmployeeId(tenantId, employeeId).stream()
                .map(HrmRepositoryConverter::toData).toList();
    }

    @Override
    public List<AssignmentData> lockByEmployeeId(long tenantId, long employeeId) {
        return mapper().selectByEmployeeIdForUpdate(tenantId, employeeId).stream()
                .map(HrmRepositoryConverter::toData).toList();
    }

    @Override
    public int countOpenReportees(long tenantId, long reportToAssignmentId) {
        return mapper().countOpenReportees(tenantId, reportToAssignmentId);
    }

    @Override
    public int countValidPrimary(long tenantId, long employeeId, LocalDate asOf) {
        return mapper().countValidPrimary(tenantId, employeeId, asOf);
    }

    @Override
    public AssignmentData insert(AssignmentData assignment) {
        AssignmentPo po = HrmRepositoryConverter.toPo(assignment);
        mapper().insert(po);
        return HrmRepositoryConverter.toData(po);
    }

    @Override
    public int updateClose(long tenantId, long id, int version, LocalDate validTo, long updaterId,
                           Instant updateTime) {
        return mapper().updateClose(tenantId, id, version, validTo, updaterId, updateTime, null);
    }

    @Override
    public PageResult<SubordinateData> pageSubordinates(long tenantId, long managerAssignmentId, LocalDate asOf,
                                                        PageQuery query) {
        var page = PageAssembler.<SubordinateRowData>toPage(query);
        var result = mapper().selectSubordinatesPage(page, tenantId, managerAssignmentId, asOf);
        return PageAssembler.toResult(result, query, row -> new SubordinateData(row.getEmployeeId(),
                row.getEmployeeNo(), row.getEmployeeName(), row.getAssignmentId(), row.getOrgId(),
                row.getPositionId(), row.getValidFrom(), row.getReportToAssignmentId()));
    }

    @Override
    public PageResult<RosterData> pageRoster(long tenantId, LocalDate asOf, List<Long> orgIds,
                                             boolean includeProbation, PageQuery query) {
        var page = PageAssembler.<RosterRowData>toPage(query);
        var result = mapper().selectRosterPage(page, tenantId, asOf, orgIds, includeProbation);
        return PageAssembler.toResult(result, query, row -> new RosterData(row.getEmployeeId(),
                row.getEmployeeNo(), row.getEmployeeName(), row.getEmploymentId(), row.getLegalEntityId(),
                row.getOrgId(), row.getPositionId(), row.getReportToAssignmentId(), row.getStartDate(),
                row.getEmploymentStatus()));
    }

    @Override
    public List<OrgHeadcountResult> aggregateOrgHeadcount(long tenantId, LocalDate asOf, List<Long> orgIds,
                                                          boolean includeProbation) {
        List<OrgHeadcountData> rows = mapper().selectOrgHeadcount(tenantId, asOf, orgIds, includeProbation);
        return rows.stream().map(row -> new OrgHeadcountResult(row.getOrgId(), row.getHeadcount())).toList();
    }

    @Override
    public PageResult<ProbationDueData> pageProbationDue(long tenantId, LocalDate dueFrom, LocalDate dueTo,
                                                         Long orgId, LocalDate today, PageQuery query) {
        var page = PageAssembler.<ProbationDueRowData>toPage(query);
        var result = mapper().selectProbationDuePage(page, tenantId, dueFrom, dueTo, orgId, today);
        return PageAssembler.toResult(result, query, row -> new ProbationDueData(row.getEmployeeId(),
                row.getEmployeeNo(), row.getEmployeeName(), row.getOrgId(), row.getPositionId(),
                row.getEmploymentId(), row.getStartDate(), row.getProbationEndDate()));
    }
}
