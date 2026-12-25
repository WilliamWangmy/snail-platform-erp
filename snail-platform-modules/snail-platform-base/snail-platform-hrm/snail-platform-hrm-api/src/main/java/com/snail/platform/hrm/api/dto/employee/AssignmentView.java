package com.snail.platform.hrm.api.dto.employee;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDate;

/**
 * 员工任职历史记录；日期按半开区间解释。
 *
 * @param assignmentId 任职 ID
 * @param employeeId 员工 ID
 * @param employmentId 雇佣 ID
 * @param orgId 组织 ID
 * @param orgName 组织显示名称
 * @param positionId 岗位 ID
 * @param positionName 岗位显示名称
 * @param reportToAssignmentId 汇报经理任职 ID
 * @param validFrom 生效日（含）
 * @param validTo 终止日（不含），空表示未关闭
 * @param isPrimary 是否主任职
 */
public record AssignmentView(
        @JsonSerialize(using = ToStringSerializer.class) Long assignmentId,
        @JsonSerialize(using = ToStringSerializer.class) Long employeeId,
        @JsonSerialize(using = ToStringSerializer.class) Long employmentId,
        @JsonSerialize(using = ToStringSerializer.class) Long orgId,
        String orgName,
        @JsonSerialize(using = ToStringSerializer.class) Long positionId,
        String positionName,
        @JsonSerialize(using = ToStringSerializer.class) Long reportToAssignmentId,
        LocalDate validFrom,
        LocalDate validTo,
        boolean isPrimary) {
}
