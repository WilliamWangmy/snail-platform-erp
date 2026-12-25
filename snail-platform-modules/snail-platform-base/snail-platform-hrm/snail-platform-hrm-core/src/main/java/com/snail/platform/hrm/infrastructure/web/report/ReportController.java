package com.snail.platform.hrm.infrastructure.web.report;

import com.snail.platform.framework.core.response.ApiResponse;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.framework.security.permission.RequiresPermission;
import com.snail.platform.hrm.api.dto.report.OrgHeadcount;
import com.snail.platform.hrm.api.dto.report.ProbationDueQuery;
import com.snail.platform.hrm.api.dto.report.ProbationDueRow;
import com.snail.platform.hrm.api.dto.report.RosterQuery;
import com.snail.platform.hrm.api.dto.report.RosterRow;
import com.snail.platform.hrm.api.dto.report.SubordinateQuery;
import com.snail.platform.hrm.api.dto.report.SubordinateSummary;
import com.snail.platform.hrm.application.report.ReportApplicationService;
import java.time.LocalDate;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 人事报表与直接下属查询接口：统一要求 hrm:report:view 权限。
 */
@RestController
@RequestMapping("/api/v1/hrm")
public class ReportController {

    /** 报表应用服务。 */
    private final ReportApplicationService reports;

    /**
     * 创建报表控制器。
     *
     * @param reports 报表应用服务
     */
    public ReportController(ReportApplicationService reports) {
        this.reports = reports;
    }

    /**
     * 查询某日花名册。
     *
     * <p>GET /api/v1/hrm/reports/roster，权限 hrm:report:view。</p>
     *
     * @param asOf 基准日，空时使用业务日
     * @param orgId 组织过滤，可空
     * @param includeSubtree 是否包含当前组织子树，默认 false
     * @param includeProbation 是否包含试用状态，默认 true
     * @param pageNum 页码
     * @param pageSize 每页条数
     * @return 花名册分页结果
     */
    @GetMapping("/reports/roster")
    @RequiresPermission("hrm:report:view")
    public ApiResponse<PageResult<RosterRow>> roster(@RequestParam(required = false) LocalDate asOf,
                                                     @RequestParam(required = false) Long orgId,
                                                     @RequestParam(defaultValue = "false") boolean includeSubtree,
                                                     @RequestParam(defaultValue = "true") boolean includeProbation,
                                                     @RequestParam(required = false) Integer pageNum,
                                                     @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.success(reports.roster(
                new RosterQuery(asOf, orgId, includeSubtree, includeProbation, pageNum, pageSize)));
    }

    /**
     * 按组织聚合某日有效主任职人数。
     *
     * <p>GET /api/v1/hrm/reports/org-headcount，权限 hrm:report:view。</p>
     *
     * @param rootOrgId 根组织过滤，可空
     * @param asOf 基准日，空时使用业务日
     * @param includeProbation 是否包含试用期，默认 true
     * @return 组织人数列表
     */
    @GetMapping("/reports/org-headcount")
    @RequiresPermission("hrm:report:view")
    public ApiResponse<List<OrgHeadcount>> orgHeadcount(@RequestParam(required = false) Long rootOrgId,
                                                        @RequestParam(required = false) LocalDate asOf,
                                                        @RequestParam(defaultValue = "true") boolean includeProbation) {
        return ApiResponse.success(reports.orgHeadcount(rootOrgId, asOf, includeProbation));
    }

    /**
     * 查询试用期到期人员计划清单。
     *
     * <p>GET /api/v1/hrm/reports/probation-due，权限 hrm:report:view。</p>
     *
     * @param dueFrom 试用期结束日起始日
     * @param dueTo 试用期结束日结束日
     * @param orgId 当前主任职组织过滤，可空
     * @param pageNum 页码
     * @param pageSize 每页条数
     * @return 到期清单分页结果
     */
    @GetMapping("/reports/probation-due")
    @RequiresPermission("hrm:report:view")
    public ApiResponse<PageResult<ProbationDueRow>> probationDue(
            @RequestParam(required = false) LocalDate dueFrom,
            @RequestParam(required = false) LocalDate dueTo,
            @RequestParam(required = false) Long orgId,
            @RequestParam(required = false) Integer pageNum,
            @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.success(reports.probationDue(
                new ProbationDueQuery(dueFrom, dueTo, orgId, pageNum, pageSize)));
    }

    /**
     * 查询某经理任职在指定日期的直接下属（仅直接一层）。
     *
     * <p>GET /api/v1/hrm/assignments/{id}/subordinates，权限 hrm:report:view。</p>
     *
     * @param id 经理任职 ID
     * @param asOf 基准日，空时使用业务日
     * @param pageNum 页码
     * @param pageSize 每页条数
     * @return 直接下属分页结果
     */
    @GetMapping("/assignments/{id}/subordinates")
    @RequiresPermission("hrm:report:view")
    public ApiResponse<PageResult<SubordinateSummary>> subordinates(@PathVariable long id,
                                                                     @RequestParam(required = false) LocalDate asOf,
                                                                     @RequestParam(required = false) Integer pageNum,
                                                                     @RequestParam(required = false) Integer pageSize) {
        return ApiResponse.success(reports.subordinates(id, new SubordinateQuery(asOf, pageNum, pageSize)));
    }
}
