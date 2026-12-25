package com.snail.platform.hrm.api.dto.report;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDate;

/**
 * 试用期到期人员行；表示当前仍在试用期且未结束雇佣的到期计划。
 *
 * @param employeeId 员工 ID
 * @param employeeNo 工号
 * @param employeeName 姓名
 * @param orgId 当前主任职组织 ID
 * @param positionId 当前主任职岗位 ID
 * @param employmentId 雇佣 ID
 * @param startDate 雇佣开始日
 * @param probationEndDate 计划试用期结束日
 */
public record ProbationDueRow(
        @JsonSerialize(using = ToStringSerializer.class) Long employeeId,
        String employeeNo,
        String employeeName,
        @JsonSerialize(using = ToStringSerializer.class) Long orgId,
        @JsonSerialize(using = ToStringSerializer.class) Long positionId,
        @JsonSerialize(using = ToStringSerializer.class) Long employmentId,
        LocalDate startDate,
        LocalDate probationEndDate) {
}
