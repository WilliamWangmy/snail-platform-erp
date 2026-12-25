package com.snail.platform.hrm.api.dto.report;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDate;

/**
 * 经理任职的直接下属摘要。
 *
 * @param employeeId 下属员工 ID
 * @param employeeNo 工号
 * @param employeeName 姓名
 * @param assignmentId 下属任职 ID
 * @param orgId 下属任职组织 ID
 * @param positionId 下属任职岗位 ID
 * @param validFrom 任职生效日
 * @param reportToAssignmentId 指向的经理任职 ID
 */
public record SubordinateSummary(
        @JsonSerialize(using = ToStringSerializer.class) Long employeeId,
        String employeeNo,
        String employeeName,
        @JsonSerialize(using = ToStringSerializer.class) Long assignmentId,
        @JsonSerialize(using = ToStringSerializer.class) Long orgId,
        @JsonSerialize(using = ToStringSerializer.class) Long positionId,
        LocalDate validFrom,
        @JsonSerialize(using = ToStringSerializer.class) Long reportToAssignmentId) {
}
