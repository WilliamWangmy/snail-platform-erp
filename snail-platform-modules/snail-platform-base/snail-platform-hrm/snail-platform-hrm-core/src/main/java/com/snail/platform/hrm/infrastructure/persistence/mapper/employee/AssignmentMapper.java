package com.snail.platform.hrm.infrastructure.persistence.mapper.employee;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.snail.platform.hrm.infrastructure.persistence.po.employee.AssignmentPo;
import com.snail.platform.hrm.infrastructure.persistence.row.report.OrgHeadcountData;
import com.snail.platform.hrm.infrastructure.persistence.row.report.ProbationDueRowData;
import com.snail.platform.hrm.infrastructure.persistence.row.report.RosterRowData;
import com.snail.platform.hrm.infrastructure.persistence.row.report.SubordinateRowData;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 有效期任职与报表查询数据访问；所有日期口径均为半开区间。
 */
@Mapper
public interface AssignmentMapper extends BaseMapper<AssignmentPo> {

    /** 按租户查询单个未删除任职。 */
    AssignmentPo selectCurrentById(@Param("tenantId") long tenantId, @Param("id") long id);

    /** 查询员工全部任职历史，按生效日与 ID 倒序。 */
    List<AssignmentPo> selectByEmployeeId(@Param("tenantId") long tenantId, @Param("employeeId") long employeeId);

    /** 按 ID 升序锁定员工全部任职行。 */
    List<AssignmentPo> selectByEmployeeIdForUpdate(@Param("tenantId") long tenantId,
                                                   @Param("employeeId") long employeeId);

    /** 统计指向某任职且未关闭（valid_to IS NULL）的直接下属任职数量。 */
    int countOpenReportees(@Param("tenantId") long tenantId,
                           @Param("reportToAssignmentId") long reportToAssignmentId);

    /** 统计员工指定业务日有效的主职数量，用于异动后不变量验算。 */
    int countValidPrimary(@Param("tenantId") long tenantId, @Param("employeeId") long employeeId,
                          @Param("asOf") LocalDate asOf);

    /** 乐观锁关闭任职：写入终止日与更新审计。 */
    int updateClose(@Param("tenantId") long tenantId, @Param("id") long id, @Param("version") int version,
                    @Param("validTo") LocalDate validTo, @Param("updaterId") long updaterId,
                    @Param("updateTime") Instant updateTime, @Param("et") Object et);

    /** 分页查询某经理任职在指定日期的直接有效下属。 */
    IPage<SubordinateRowData> selectSubordinatesPage(IPage<SubordinateRowData> page,
                                                     @Param("tenantId") long tenantId,
                                                     @Param("managerAssignmentId") long managerAssignmentId,
                                                     @Param("asOf") LocalDate asOf);

    /** 分页查询某日花名册（有效雇佣 + 有效主任职，可选组织范围与试用过滤）。 */
    IPage<RosterRowData> selectRosterPage(IPage<RosterRowData> page,
                                          @Param("tenantId") long tenantId,
                                          @Param("asOf") LocalDate asOf,
                                          @Param("orgIds") List<Long> orgIds,
                                          @Param("includeProbation") boolean includeProbation);

    /** 按组织聚合某日有效主任职员工数。 */
    List<OrgHeadcountData> selectOrgHeadcount(@Param("tenantId") long tenantId,
                                              @Param("asOf") LocalDate asOf,
                                              @Param("orgIds") List<Long> orgIds,
                                              @Param("includeProbation") boolean includeProbation);

    /** 分页查询当前仍处试用期且未结束雇佣的到期计划清单。 */
    IPage<ProbationDueRowData> selectProbationDuePage(IPage<ProbationDueRowData> page,
                                                       @Param("tenantId") long tenantId,
                                                       @Param("dueFrom") LocalDate dueFrom,
                                                       @Param("dueTo") LocalDate dueTo,
                                                       @Param("orgId") Long orgId,
                                                       @Param("today") LocalDate today);
}
