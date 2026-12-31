package com.snail.platform.hrm.application.report;

import com.snail.platform.framework.core.error.BizException;
import com.snail.platform.framework.core.query.PageLimits;
import com.snail.platform.framework.core.query.PageQuery;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.hrm.application.common.HrmPages;
import com.snail.platform.hrm.application.common.HrmPersistenceErrors;
import com.snail.platform.hrm.application.domain.OrgHeadcountResult;
import com.snail.platform.hrm.application.domain.OrganizationData;
import com.snail.platform.hrm.application.repository.AssignmentRepository;
import com.snail.platform.hrm.application.repository.OrganizationRepository;
import com.snail.platform.hrm.api.dto.report.OrgHeadcount;
import com.snail.platform.hrm.api.dto.report.ProbationDueQuery;
import com.snail.platform.hrm.api.dto.report.ProbationDueRow;
import com.snail.platform.hrm.api.dto.report.RosterQuery;
import com.snail.platform.hrm.api.dto.report.RosterRow;
import com.snail.platform.hrm.api.dto.report.SubordinateQuery;
import com.snail.platform.hrm.api.dto.report.SubordinateSummary;
import com.snail.platform.hrm.api.enums.employee.EmploymentStatus;
import com.snail.platform.hrm.api.error.HrmErrorCode;
import com.snail.platform.hrm.config.BusinessDateProvider;
import com.snail.platform.hrm.config.HrmTenantContext;
import com.snail.platform.hrm.config.HrmTransactions;
import com.snail.platform.hrm.domain.organization.OrganizationTreePolicy;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/**
 * 人事报表应用服务：花名册、组织人数、试用期到期与直接下属均按查询基准日与半开区间口径只读计算。
 */
@Service
public class ReportApplicationService {

    /** 试用期到期查询单次允许的最大跨度天数（闭区间差值上限）。 */
    private static final long MAX_PROBATION_QUERY_SPAN_DAYS = 366L;

    /** 任职与报表仓库。 */
    private final AssignmentRepository assignments;
    /** 组织主数据仓库。 */
    private final OrganizationRepository organizations;
    /** HRM 模块事务入口。 */
    private final HrmTransactions transactions;
    /** 可信租户上下文。 */
    private final HrmTenantContext tenantContext;
    /** 业务日期提供者。 */
    private final BusinessDateProvider dates;

    /**
     * 创建报表应用服务。
     *
     * @param assignments 任职与报表仓库
     * @param organizations 组织主数据仓库
     * @param transactions 模块事务入口
     * @param tenantContext 可信租户上下文
     * @param dates 业务日期提供者
     */
    public ReportApplicationService(AssignmentRepository assignments, OrganizationRepository organizations,
                                    HrmTransactions transactions, HrmTenantContext tenantContext,
                                    BusinessDateProvider dates) {
        this.assignments = assignments;
        this.organizations = organizations;
        this.transactions = transactions;
        this.tenantContext = tenantContext;
        this.dates = dates;
    }

    /**
     * 查询某日花名册；orgId 指定时按显式 includeSubtree 决定是否按当前组织树展开子树。
     *
     * @param query 花名册查询条件
     * @return 花名册分页结果
     */
    public PageResult<RosterRow> roster(RosterQuery query) {
        if (query == null) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        LocalDate asOf = query.asOf() == null ? dates.today() : query.asOf();
        boolean includeSubtree = Boolean.TRUE.equals(query.includeSubtree());
        boolean includeProbation = query.includeProbation() == null || query.includeProbation();
        return HrmPersistenceErrors.translate(() -> transactions.read(() -> {
            long tenantId = tenantContext.requireTenantId();
            // 指定了 orgId 但根组织不存在时返回空页，避免退化为全租户查询。
            List<Long> orgIds = resolveOrgScope(tenantId, query.orgId(), includeSubtree);
            if (query.orgId() != null && orgIds.isEmpty()) {
                return emptyPage(query);
            }
            var result = assignments.pageRoster(tenantId, asOf, orgIds, includeProbation, query);
            return HrmPages.map(result, row -> new RosterRow(
                    row.employeeId(), row.employeeNo(), row.employeeName(), row.employmentId(),
                    row.legalEntityId(), row.orgId(), row.positionId(), row.reportToAssignmentId(),
                    row.startDate(), EmploymentStatus.valueOf(row.employmentStatus())));
        }));
    }

    /**
     * 按组织聚合某日有效主任职人数；rootOrgId 为空时统计全部组织，指定时统计当前组织子树。
     *
     * @param rootOrgId 根组织 ID，可空
     * @param asOf 统计基准日，空时使用业务日
     * @param includeProbation 是否包含试用期主任职，默认 true
     * @return 按组织 ID 升序的人数列表
     */
    public List<OrgHeadcount> orgHeadcount(Long rootOrgId, LocalDate asOf, Boolean includeProbation) {
        LocalDate effectiveAsOf = asOf == null ? dates.today() : asOf;
        boolean includeProbationFlag = includeProbation == null || includeProbation;
        return HrmPersistenceErrors.translate(() -> transactions.read(() -> {
            long tenantId = tenantContext.requireTenantId();
            // rootOrgId 指定时按当前组织树展开子树；未指定时 orgIds=null 表示统计全部组织。
            List<Long> orgIds = rootOrgId == null ? null : resolveOrgScope(tenantId, rootOrgId, true);
            if (rootOrgId != null && orgIds.isEmpty()) {
                return List.of();
            }
            List<OrgHeadcountResult> rows = assignments.aggregateOrgHeadcount(
                    tenantId, effectiveAsOf, orgIds, includeProbationFlag);
            List<OrgHeadcount> result = new java.util.ArrayList<>(rows.size());
            for (OrgHeadcountResult row : rows) {
                // 聚合 SQL 理论上非空，缺失计数按 0 兜底。
                long headcount = row.headcount() == null ? 0L : row.headcount();
                result.add(new OrgHeadcount(row.orgId(), headcount));
            }
            return result;
        }));
    }

    /**
     * 查询当前仍处试用期且未结束雇佣的到期计划清单；闭区间查询且限制单次跨度。
     *
     * @param query 到期清单查询条件
     * @return 到期清单分页结果
     */
    public PageResult<ProbationDueRow> probationDue(ProbationDueQuery query) {
        // 到期区间为必填闭区间，反序或超过单次跨度上限均按日期非法拒绝。
        if (query == null || query.dueFrom() == null || query.dueTo() == null
                || query.dueFrom().isAfter(query.dueTo())
                || ChronoUnit.DAYS.between(query.dueFrom(), query.dueTo()) > MAX_PROBATION_QUERY_SPAN_DAYS) {
            throw new BizException(HrmErrorCode.CHANGE_INVALID_DATE);
        }
        return HrmPersistenceErrors.translate(() -> transactions.read(() -> {
            long tenantId = tenantContext.requireTenantId();
            // 只统计当前仍处试用期且雇佣未结束的主任职，以业务日作为“当前”判断基准。
            LocalDate today = dates.today();
            var result = assignments.pageProbationDue(tenantId, query.dueFrom(), query.dueTo(),
                    query.orgId(), today, query);
            return HrmPages.map(result, row -> new ProbationDueRow(
                    row.employeeId(), row.employeeNo(), row.employeeName(), row.orgId(),
                    row.positionId(), row.employmentId(), row.startDate(), row.probationEndDate()));
        }));
    }

    /**
     * 查询某经理任职在指定日期的直接有效下属（仅直接一层，不递归）。
     *
     * @param assignmentId 经理任职 ID
     * @param query 下属分页查询条件
     * @return 直接下属分页结果；任职不存在返回 404，存在但无下属返回空页
     */
    public PageResult<SubordinateSummary> subordinates(long assignmentId, SubordinateQuery query) {
        if (query == null) {
            throw new BizException(HrmErrorCode.REQUEST_INVALID);
        }
        LocalDate asOf = query.asOf() == null ? dates.today() : query.asOf();
        return HrmPersistenceErrors.translate(() -> transactions.read(() -> {
            long tenantId = tenantContext.requireTenantId();
            // 经理任职必须存在，否则按 404 契约返回 ASSIGNMENT_NOT_FOUND；仅查直接一层下属。
            if (assignments.findById(tenantId, assignmentId) == null) {
                throw new BizException(HrmErrorCode.ASSIGNMENT_NOT_FOUND);
            }
            var result = assignments.pageSubordinates(tenantId, assignmentId, asOf, query);
            return HrmPages.map(result, row -> new SubordinateSummary(
                    row.employeeId(), row.employeeNo(), row.employeeName(), row.assignmentId(),
                    row.orgId(), row.positionId(), row.validFrom(), row.reportToAssignmentId()));
        }));
    }

    /**
     * 解析报表组织范围：未传 orgId 返回 null 表示不限制；传 orgId 时按当前组织树计算子树（含根自身）。
     *
     * @param tenantId 租户 ID
     * @param orgId 组织 ID，可空
     * @param includeSubtree 是否展开子树
     * @return 组织 ID 列表；未限制时为 null，根不存在时为空列表
     */
    private List<Long> resolveOrgScope(long tenantId, Long orgId, boolean includeSubtree) {
        if (orgId == null) {
            return null;
        }
        if (!includeSubtree) {
            return List.of(orgId);
        }
        // 组织树规模在 P0 可控，直接加载租户组织映射后在内存展开子树。
        List<OrganizationData> organizationList = organizations.findAll(tenantId);
        Map<Long, Long> parentById = new LinkedHashMap<>();
        for (OrganizationData organization : organizationList) {
            parentById.put(organization.getId(), organization.getParentId());
        }
        return OrganizationTreePolicy.collectSubtree(orgId, parentById);
    }

    /**
     * 按框架分页归一化规则构造空分页结果。
     *
     * @param query 分页查询
     * @return 空分页结果
     */
    private static <T> PageResult<T> emptyPage(PageQuery query) {
        PageLimits.Normalized normalized = PageLimits.normalize(query);
        return PageResult.empty(normalized.pageNum(), normalized.pageSize());
    }
}
