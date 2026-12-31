package com.snail.platform.hrm.application.repository;

import com.snail.platform.framework.core.query.PageQuery;
import com.snail.platform.framework.core.response.PageResult;
import com.snail.platform.hrm.application.domain.AssignmentData;
import com.snail.platform.hrm.application.domain.OrgHeadcountResult;
import com.snail.platform.hrm.application.domain.ProbationDueData;
import com.snail.platform.hrm.application.domain.RosterData;
import com.snail.platform.hrm.application.domain.SubordinateData;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 有效期任职与人事报表仓库端口。
 */
public interface AssignmentRepository {

    /** 查询单个未删除任职。 */
    AssignmentData findById(long tenantId, long id);

    /** 查询员工全部任职历史。 */
    List<AssignmentData> findByEmployeeId(long tenantId, long employeeId);

    /** 按 ID 升序锁定员工全部任职。 */
    List<AssignmentData> lockByEmployeeId(long tenantId, long employeeId);

    /** 统计直接汇报到该任职且未关闭的下属任职数量。 */
    int countOpenReportees(long tenantId, long reportToAssignmentId);

    /** 统计员工指定业务日有效的主职数量。 */
    int countValidPrimary(long tenantId, long employeeId, LocalDate asOf);

    /** 新增任职并返回含自增 ID 与审计字段的数据。 */
    AssignmentData insert(AssignmentData assignment);

    /** 乐观锁关闭任职。 */
    int updateClose(long tenantId, long id, int version, LocalDate validTo, long updaterId, Instant updateTime);

    /** 分页查询某经理任职在指定日期的直接有效下属。 */
    PageResult<SubordinateData> pageSubordinates(long tenantId, long managerAssignmentId, LocalDate asOf,
                                                 PageQuery query);

    /** 分页查询某日花名册。 */
    PageResult<RosterData> pageRoster(long tenantId, LocalDate asOf, List<Long> orgIds, boolean includeProbation,
                                      PageQuery query);

    /** 按组织聚合某日有效主任职员工数。 */
    List<OrgHeadcountResult> aggregateOrgHeadcount(long tenantId, LocalDate asOf, List<Long> orgIds,
                                                   boolean includeProbation);

    /** 分页查询当前仍处试用期且未结束雇佣的到期清单。 */
    PageResult<ProbationDueData> pageProbationDue(long tenantId, LocalDate dueFrom, LocalDate dueTo, Long orgId,
                                                  LocalDate today, PageQuery query);
}
