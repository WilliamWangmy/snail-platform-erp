package com.snail.platform.hrm.application.domain;

import java.time.LocalDate;

/**
 * 试用期到期清单查询数据。
 *
 * @param employeeId 员工 ID
 * @param employeeNo 工号
 * @param employeeName 员工姓名
 * @param orgId 主任职组织 ID
 * @param positionId 主任职岗位 ID
 * @param employmentId 雇佣 ID
 * @param startDate 雇佣开始日
 * @param probationEndDate 计划试用期结束日
 */
public record ProbationDueData(Long employeeId, String employeeNo, String employeeName, Long orgId,
                               Long positionId, Long employmentId, LocalDate startDate,
                               LocalDate probationEndDate) {
}
