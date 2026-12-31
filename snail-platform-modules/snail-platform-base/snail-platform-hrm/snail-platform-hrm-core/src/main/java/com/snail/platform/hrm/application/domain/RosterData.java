package com.snail.platform.hrm.application.domain;

import java.time.LocalDate;

/**
 * 某日花名册查询数据。
 *
 * @param employeeId 员工 ID
 * @param employeeNo 工号
 * @param employeeName 员工姓名
 * @param employmentId 有效雇佣 ID
 * @param legalEntityId 雇佣法人组织 ID
 * @param orgId 主任职组织 ID
 * @param positionId 主任职岗位 ID
 * @param reportToAssignmentId 汇报经理任职 ID
 * @param startDate 雇佣开始日
 * @param employmentStatus 基准日雇佣状态编码
 */
public record RosterData(Long employeeId, String employeeNo, String employeeName, Long employmentId,
                         Long legalEntityId, Long orgId, Long positionId, Long reportToAssignmentId,
                         LocalDate startDate, String employmentStatus) {
}
