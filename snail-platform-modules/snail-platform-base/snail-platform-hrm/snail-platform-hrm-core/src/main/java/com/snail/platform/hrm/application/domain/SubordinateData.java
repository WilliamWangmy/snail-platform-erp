package com.snail.platform.hrm.application.domain;

import java.time.LocalDate;

/**
 * 经理任职直接下属分页查询数据。
 *
 * @param employeeId 下属员工 ID
 * @param employeeNo 工号
 * @param employeeName 员工姓名
 * @param assignmentId 下属任职 ID
 * @param orgId 任职组织 ID
 * @param positionId 任职岗位 ID
 * @param validFrom 任职生效日
 * @param reportToAssignmentId 直接汇报经理任职 ID
 */
public record SubordinateData(Long employeeId, String employeeNo, String employeeName, Long assignmentId,
                              Long orgId, Long positionId, LocalDate validFrom, Long reportToAssignmentId) {
}
