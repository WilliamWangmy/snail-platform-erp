package com.snail.platform.hrm.api.dto.employee;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.ToStringSerializer;

import java.time.LocalDate;

/**
 * 敏感资料详情；仅持有 profile:view 权限时返回，证件号已解密，toString 不输出明文。
 *
 * @param employeeId 员工 ID
 * @param genderCode 性别编码
 * @param birthDate 出生日期
 * @param mobile 手机号
 * @param email 电子邮箱
 * @param idType 证件类型
 * @param idNo 解密后的证件号
 * @param version 档案版本
 */
public record EmployeeProfileView(
        @JsonSerialize(using = ToStringSerializer.class) Long employeeId,
        String genderCode,
        LocalDate birthDate,
        String mobile,
        String email,
        String idType,
        String idNo,
        int version) {

    /**
     * 脱敏输出，避免日志或异常链路泄漏证件号。
     *
     * @return 脱敏后的字段摘要
     */
    @Override
    public String toString() {
        return "EmployeeProfileView[employeeId=" + employeeId + ", genderCode=" + genderCode + ", birthDate="
                + birthDate + ", mobile=" + mobile + ", email=" + email + ", idType=" + idType
                + ", idNo=***, version=" + version + "]";
    }
}
