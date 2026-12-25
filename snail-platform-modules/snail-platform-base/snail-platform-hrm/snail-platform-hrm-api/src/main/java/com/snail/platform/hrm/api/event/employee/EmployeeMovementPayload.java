package com.snail.platform.hrm.api.event.employee;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import com.snail.platform.hrm.api.enums.change.ChangeType;
import com.snail.platform.hrm.api.enums.employee.EmploymentStatus;
import com.snail.platform.hrm.api.enums.employee.EmploymentType;
import java.time.Instant;
import java.time.LocalDate;

/**
 * 员工异动事件载荷；仅包含身份、雇佣/任职标识与状态事实，绝不包含证件、联系方式和原始备注。
 *
 * @param changeId 异动流水主键
 * @param changeType 异动类型
 * @param rehire 是否再次入职；仅 ONBOARD 有区分意义
 * @param employeeId 员工主键
 * @param employeeNo 工号
 * @param employeeName 员工姓名快照
 * @param effectiveDate 异动生效日；离职为雇佣结束日
 * @param employmentType 关联雇佣类型
 * @param legalEntityId 异动后或离职前雇佣法人 ID
 * @param fromEmploymentId 异动前雇佣 ID，入职为空
 * @param toEmploymentId 异动后雇佣 ID，离职为同一雇佣 ID
 * @param fromPrimaryAssignmentId 异动前主任职 ID，入职为空
 * @param toPrimaryAssignmentId 异动后主任职 ID，离职为空
 * @param fromStatus 异动前雇佣状态，入职为空
 * @param toStatus 异动后雇佣状态
 * @param orgId 异动后有效主任职组织 ID，离职为空
 * @param positionId 异动后有效主任职岗位 ID，离职为空
 * @param reportToAssignmentId 异动后有效主任职汇报经理任职 ID，离职为空
 * @param occurredAt 异动流水创建瞬时（UTC）
 */
public record EmployeeMovementPayload(
        @JsonSerialize(using = ToStringSerializer.class) Long changeId,
        ChangeType changeType,
        boolean rehire,
        @JsonSerialize(using = ToStringSerializer.class) Long employeeId,
        String employeeNo,
        String employeeName,
        LocalDate effectiveDate,
        EmploymentType employmentType,
        @JsonSerialize(using = ToStringSerializer.class) Long legalEntityId,
        @JsonSerialize(using = ToStringSerializer.class) Long fromEmploymentId,
        @JsonSerialize(using = ToStringSerializer.class) Long toEmploymentId,
        @JsonSerialize(using = ToStringSerializer.class) Long fromPrimaryAssignmentId,
        @JsonSerialize(using = ToStringSerializer.class) Long toPrimaryAssignmentId,
        EmploymentStatus fromStatus,
        EmploymentStatus toStatus,
        @JsonSerialize(using = ToStringSerializer.class) Long orgId,
        @JsonSerialize(using = ToStringSerializer.class) Long positionId,
        @JsonSerialize(using = ToStringSerializer.class) Long reportToAssignmentId,
        Instant occurredAt) {
}
