package com.snail.platform.hrm.api.dto.employee;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import com.snail.platform.hrm.api.enums.employee.EmploymentStatus;
import java.time.LocalDate;

/**
 * 员工列表摘要，仅含基本档案与指定基准日有效主职/雇佣信息，不含敏感资料。
 *
 * @param id 员工 ID
 * @param employeeNo 工号
 * @param name 姓名
 * @param orgId 有效主任职组织 ID
 * @param orgName 组织显示名称
 * @param positionId 有效主任职岗位 ID
 * @param positionName 岗位显示名称
 * @param employmentId 有效雇佣 ID
 * @param employmentStatus 基准日解释的雇佣状态
 * @param validFrom 当前主任职生效日
 */
public record EmployeeSummary(
        @JsonSerialize(using = ToStringSerializer.class) Long id,
        String employeeNo,
        String name,
        @JsonSerialize(using = ToStringSerializer.class) Long orgId,
        String orgName,
        @JsonSerialize(using = ToStringSerializer.class) Long positionId,
        String positionName,
        @JsonSerialize(using = ToStringSerializer.class) Long employmentId,
        EmploymentStatus employmentStatus,
        LocalDate validFrom) {
}
