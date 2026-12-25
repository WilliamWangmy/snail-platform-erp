package com.snail.platform.hrm.api.dto.change;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import com.snail.platform.hrm.api.enums.change.ChangeType;
import com.snail.platform.hrm.api.enums.employee.EmploymentStatus;
import java.time.LocalDate;

/**
 * 异动创建统一结果；replayed=true 表示幂等重放首次成功结果。
 *
 * @param changeId 异动流水 ID
 * @param changeType 异动类型
 * @param rehire 是否再次入职
 * @param employeeId 员工 ID
 * @param employeeNo 工号
 * @param effectiveDate 异动生效日；离职为雇佣结束日
 * @param fromEmploymentId 异动前雇佣 ID
 * @param toEmploymentId 异动后雇佣 ID
 * @param fromPrimaryAssignmentId 异动前主任职 ID
 * @param toPrimaryAssignmentId 异动后主任职 ID
 * @param fromStatus 异动前雇佣状态
 * @param toStatus 异动后雇佣状态
 * @param replayed 是否为幂等重放
 */
public record EmployeeChangeResult(
        @JsonSerialize(using = ToStringSerializer.class) Long changeId,
        ChangeType changeType,
        boolean rehire,
        @JsonSerialize(using = ToStringSerializer.class) Long employeeId,
        String employeeNo,
        LocalDate effectiveDate,
        @JsonSerialize(using = ToStringSerializer.class) Long fromEmploymentId,
        @JsonSerialize(using = ToStringSerializer.class) Long toEmploymentId,
        @JsonSerialize(using = ToStringSerializer.class) Long fromPrimaryAssignmentId,
        @JsonSerialize(using = ToStringSerializer.class) Long toPrimaryAssignmentId,
        EmploymentStatus fromStatus,
        EmploymentStatus toStatus,
        boolean replayed) {
}
