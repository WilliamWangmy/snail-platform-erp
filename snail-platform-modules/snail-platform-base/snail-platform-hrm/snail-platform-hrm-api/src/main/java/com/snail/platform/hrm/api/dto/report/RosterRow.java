package com.snail.platform.hrm.api.dto.report;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import com.snail.platform.hrm.api.enums.employee.EmploymentStatus;
import java.time.LocalDate;

/**
 * 某日花名册行；状态按查询日的雇佣/异动事实解释，不含敏感资料。
 *
 * @param employeeId 员工 ID
 * @param employeeNo 工号
 * @param employeeName 姓名
 * @param employmentId 有效雇佣 ID
 * @param legalEntityId 雇佣法人 ID
 * @param orgId 有效主任职组织 ID
 * @param positionId 有效主任职岗位 ID
 * @param reportToAssignmentId 汇报经理任职 ID
 * @param startDate 雇佣开始日
 * @param employmentStatus 基准日解释的状态
 */
public record RosterRow(
        @JsonSerialize(using = ToStringSerializer.class) Long employeeId,
        String employeeNo,
        String employeeName,
        @JsonSerialize(using = ToStringSerializer.class) Long employmentId,
        @JsonSerialize(using = ToStringSerializer.class) Long legalEntityId,
        @JsonSerialize(using = ToStringSerializer.class) Long orgId,
        @JsonSerialize(using = ToStringSerializer.class) Long positionId,
        @JsonSerialize(using = ToStringSerializer.class) Long reportToAssignmentId,
        LocalDate startDate,
        EmploymentStatus employmentStatus) {
}
