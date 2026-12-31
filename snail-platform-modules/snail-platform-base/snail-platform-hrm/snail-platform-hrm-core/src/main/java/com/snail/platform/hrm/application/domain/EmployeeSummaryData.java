package com.snail.platform.hrm.application.domain;

import java.time.LocalDate;

/**
 * 员工有效任职分页查询数据。
 *
 * @param id 员工 ID
 * @param employeeNo 工号
 * @param name 员工姓名
 * @param orgId 主任职组织 ID
 * @param positionId 主任职岗位 ID
 * @param employmentId 有效雇佣 ID
 * @param employmentStatus 基准日雇佣状态编码
 * @param validFrom 主任职生效日
 */
public record EmployeeSummaryData(Long id, String employeeNo, String name, Long orgId, Long positionId,
                                  Long employmentId, String employmentStatus, LocalDate validFrom) {
}
