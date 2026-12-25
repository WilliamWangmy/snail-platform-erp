package com.snail.platform.hrm.api.dto.employee;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDate;

/**
 * 敏感资料写入后的脱敏摘要；不回显完整证件号或密文。
 *
 * @param employeeId 员工 ID
 * @param genderCode 性别编码
 * @param birthDate 出生日期
 * @param mobile 手机号
 * @param email 电子邮箱
 * @param idType 证件类型
 * @param idNoMasked 脱敏证件号尾号；无证件号时为空
 * @param version 新档案版本
 */
public record EmployeeProfileSummary(
        @JsonSerialize(using = ToStringSerializer.class) Long employeeId,
        String genderCode,
        LocalDate birthDate,
        String mobile,
        String email,
        String idType,
        String idNoMasked,
        int version) {
}
