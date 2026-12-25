package com.snail.platform.hrm.api.dto.employee;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import com.snail.platform.hrm.api.enums.employee.EmploymentStatus;
import com.snail.platform.hrm.api.enums.employee.EmploymentType;
import java.time.LocalDate;

/**
 * 员工雇佣历史记录。
 *
 * @param employmentId 雇佣 ID
 * @param employeeId 员工 ID
 * @param legalEntityId 雇佣法人 ID
 * @param legalEntityName 法人显示名称
 * @param employmentType 雇佣类型
 * @param employmentStatus 当前办理状态
 * @param startDate 开始日期（含）
 * @param endDate 结束日期（不含），空表示未结束
 * @param probationEndDate 计划试用期结束日，可空
 * @param version 行版本
 */
public record EmploymentView(
        @JsonSerialize(using = ToStringSerializer.class) Long employmentId,
        @JsonSerialize(using = ToStringSerializer.class) Long employeeId,
        @JsonSerialize(using = ToStringSerializer.class) Long legalEntityId,
        String legalEntityName,
        EmploymentType employmentType,
        EmploymentStatus employmentStatus,
        LocalDate startDate,
        LocalDate endDate,
        LocalDate probationEndDate,
        int version) {
}
