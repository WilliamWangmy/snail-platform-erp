package com.snail.platform.hrm.api.dto.employee;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * 敏感资料输入；明文证件号只经传输与内存，不在 toString 中输出。
 *
 * @param genderCode 性别稳定编码
 * @param birthDate 出生日期
 * @param mobile 手机号
 * @param email 电子邮箱
 * @param idType 证件类型编码
 * @param idNo 证件号明文，落库前加密并生成 HMAC 摘要
 */
public record ProfileInput(
        @Size(max = 16, message = "{hrm.request.invalid}") String genderCode,
        LocalDate birthDate,
        @Size(max = 32, message = "{hrm.request.invalid}") String mobile,
        @Size(max = 254, message = "{hrm.request.invalid}") String email,
        @Size(max = 32, message = "{hrm.request.invalid}") String idType,
        @Size(max = 128, message = "{hrm.request.invalid}") String idNo) {

    /**
     * 生成脱敏字符串，避免异常日志或框架日志回显证件号。
     *
     * @return 脱敏后的字段摘要
     */
    @Override
    public String toString() {
        return "ProfileInput[genderCode=" + genderCode + ", birthDate=" + birthDate + ", mobile=" + mobile
                + ", email=" + email + ", idType=" + idType + ", idNo=***]";
    }
}
